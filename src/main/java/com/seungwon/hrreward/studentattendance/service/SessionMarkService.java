package com.seungwon.hrreward.studentattendance.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.PlannedSession;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.SessionPlanService;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.StudentAttendanceChangedEvent;
import com.seungwon.hrreward.studentattendance.domain.StudentSessionMark;
import com.seungwon.hrreward.studentattendance.dto.request.SessionMarkRequest;
import com.seungwon.hrreward.studentattendance.dto.response.SessionMarkResponse;
import com.seungwon.hrreward.studentattendance.repository.StudentSessionMarkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/**
 * 원장 처리: 사유 결석·출석 인정 (설계 academy.md 5.3). 그 학생에게 실제로 있는 회차에만 표시할 수 있다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SessionMarkService {

    private final StudentSessionMarkRepository markRepository;
    private final StudentService studentService;
    private final SessionPlanService sessionPlanService;
    private final StoreService storeService;
    private final StudentClosedPeriodChecker closedPeriodChecker;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional
    public SessionMarkResponse mark(Long storeId, Long userId, SessionMarkRequest request) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, request.studentId());
        PlannedSession session = sessionPlanService.findSession(storeId, student.getId(), request.scheduleId(),
                        request.date())
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_SESSION_NOT_FOUND));
        closedPeriodChecker.requireOpen(storeId, session.date());
        LocalDate today = LocalDate.now(clock);
        StudentSessionMark mark = markRepository.findOne(student.getId(), session.scheduleId(), session.date())
                .map(existing -> {
                    existing.change(request.type(), request.memo(), userId, today);
                    return existing;
                })
                .orElseGet(() -> markRepository.save(StudentSessionMark.of(student,
                        sessionPlanService.scheduleReference(session.scheduleId()), session.date(),
                        request.type(), request.memo(), userId, today)));
        markRepository.flush();
        events.publishEvent(new StudentAttendanceChangedEvent(storeId, student.getId(), session.date(), null));
        return SessionMarkResponse.from(mark);
    }

    // 표시를 지우면 방문 기록대로 다시 판정한다
    @Transactional
    public void unmark(Long storeId, Long markId) {
        storeService.requireAcademy(storeId);
        StudentSessionMark mark = markRepository.findByIdAndStoreId(markId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SESSION_MARK_NOT_FOUND));
        Long studentId = mark.getStudent().getId();
        studentService.lockStudentEntity(storeId, studentId);
        closedPeriodChecker.requireOpen(storeId, mark.getSessionDate());
        markRepository.delete(mark);
        markRepository.flush();
        events.publishEvent(new StudentAttendanceChangedEvent(storeId, studentId, mark.getSessionDate(), null));
    }

    /** 학생 파기 배치 4단계: 그 학생의 회차 표시 전부 */
    @Transactional
    public void deleteAllOfStudent(Long studentId) {
        markRepository.deleteAllOfStudent(studentId);
    }
}
