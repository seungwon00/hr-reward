package com.seungwon.hrreward.studentattendance.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.SessionPlanService;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.JudgedSession;
import com.seungwon.hrreward.studentattendance.domain.StudentAttendanceClosing;
import com.seungwon.hrreward.studentattendance.domain.StudentClosingSummary;
import com.seungwon.hrreward.studentattendance.domain.StudentMonthClosedEvent;
import com.seungwon.hrreward.studentattendance.domain.StudentMonthClosingCancelledEvent;
import com.seungwon.hrreward.studentattendance.dto.response.StudentClosingResponse;
import com.seungwon.hrreward.studentattendance.dto.response.StudentClosingResponse.Summary;
import com.seungwon.hrreward.studentattendance.repository.StudentAttendanceClosingRepository;
import com.seungwon.hrreward.studentattendance.repository.StudentClosingSummaryRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * 학생 월 마감 (설계 academy.md 5.4). 직원 근태 마감과 독립이다.
 * 끝난 달만, 그달 수강한 학생 행을 모두 잠그고 판정해 요약을 남긴 뒤 개근 보상을 적립한다(이벤트).
 * 하원 기록 없이 남은 그달 방문은 이때 닫는다. 마감된 달의 출석은 바꿀 수 없고(E010), 취소하면 개근 적립을 되돌린다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentClosingService {

    private final StudentAttendanceClosingRepository closingRepository;
    private final StudentClosingSummaryRepository summaryRepository;
    private final StudentAttendanceQueryService queryService;
    private final StudentVisitService visitService;
    private final SessionPlanService sessionPlanService;
    private final StudentService studentService;
    private final StoreService storeService;
    private final UserService userService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public List<StudentClosingResponse> getClosings(Long storeId) {
        storeService.requireAcademy(storeId);
        return closingRepository.findByStore(storeId).stream()
                .map(c -> StudentClosingResponse.of(c, List.of()))
                .toList();
    }

    public StudentClosingResponse getClosing(Long storeId, YearMonth month) {
        storeService.requireAcademy(storeId);
        StudentAttendanceClosing closing = closingRepository.findActive(storeId, month.atDay(1))
                .orElseThrow(() -> new BusinessException(ErrorCode.CLOSING_NOT_FOUND));
        return toResponse(closing);
    }

    /**
     * READ COMMITTED: 학생 행을 잠근 뒤 읽는 방문·표시가 잠금을 기다리는 동안 커밋된 수정까지 반영하게 한다
     * (REPEATABLE READ면 첫 조회 시점 스냅샷을 계속 본다)
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StudentClosingResponse close(Long storeId, Long userId, YearMonth month) {
        Store store = storeService.requireAcademy(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        StudentAttendanceClosing closing = StudentAttendanceClosing.close(store, month, userService.getReference(userId), now);
        if (closingRepository.findActive(storeId, month.atDay(1)).isPresent()) {
            throw new BusinessException(ErrorCode.ALREADY_CLOSED);
        }
        List<Student> students = studentService.lockStudentEntities(storeId,
                sessionPlanService.studentIdsEnrolledBetween(storeId, month.atDay(1), month.atEndOfMonth()));
        try {
            closingRepository.saveAndFlush(closing);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ALREADY_CLOSED);
        }

        List<StudentClosingSummary> summaries = new ArrayList<>();
        for (Student student : students) {
            visitService.closeForgottenVisit(student.getId(), now);
            List<JudgedSession> sessions = queryService.judge(storeId, student.getId(), month.atDay(1),
                    month.atEndOfMonth());
            if (!sessions.isEmpty()) {
                summaries.add(StudentClosingSummary.of(closing, student, sessions));
            }
        }
        summaryRepository.saveAll(summaries);
        events.publishEvent(new StudentMonthClosedEvent(storeId, closing.getId(), month, summaries.stream()
                .filter(StudentClosingSummary::isPerfect).map(s -> s.getStudent().getId()).toList()));
        return toResponse(closing, summaries);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StudentClosingResponse cancel(Long storeId, Long userId, YearMonth month) {
        storeService.requireAcademy(storeId);
        StudentAttendanceClosing closing = closingRepository.findActive(storeId, month.atDay(1))
                .orElseThrow(() -> new BusinessException(ErrorCode.CLOSING_NOT_FOUND));
        List<StudentClosingSummary> summaries = summaryRepository.findByClosing(closing.getId());
        studentService.lockStudentEntities(storeId, summaries.stream().map(s -> s.getStudent().getId()).toList());
        closing.cancel(userService.getReference(userId), LocalDateTime.now(clock));
        events.publishEvent(new StudentMonthClosingCancelledEvent(storeId, closing.getId()));
        return toResponse(closing, summaries);
    }

    private StudentClosingResponse toResponse(StudentAttendanceClosing closing) {
        return toResponse(closing, summaryRepository.findByClosing(closing.getId()));
    }

    private static StudentClosingResponse toResponse(StudentAttendanceClosing closing,
                                                      List<StudentClosingSummary> summaries) {
        return StudentClosingResponse.of(closing, summaries.stream().map(Summary::from).toList());
    }

    /** 학생 파기 배치 3단계: 마감 결과의 그 학생 줄 (마감 자체는 학원 단위라 남는다) */
    @Transactional
    public void deleteSummariesOfStudent(Long studentId) {
        summaryRepository.deleteAllOfStudent(studentId);
    }
}
