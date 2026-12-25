package com.seungwon.hrreward.studentattendance.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.StudentAttendanceChangedEvent;
import com.seungwon.hrreward.studentattendance.domain.StudentSessionPolicy;
import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import com.seungwon.hrreward.studentattendance.domain.VisitAction;
import com.seungwon.hrreward.studentattendance.dto.request.StudentVisitCorrectionRequest;
import com.seungwon.hrreward.studentattendance.dto.request.StudentVisitRequest;
import com.seungwon.hrreward.studentattendance.dto.response.StudentVisitResponse;
import com.seungwon.hrreward.studentattendance.dto.response.VisitResultResponse;
import com.seungwon.hrreward.studentattendance.repository.StudentVisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 학생 등원·하원 기록 (설계 academy.md 5.1·5.3). 태블릿 확정과 원장 수정 모두 학생 행 락으로 학생 단위 직렬화한다.
 * 하원 누락(등원한 날 23:59까지 하원 없음)은 배치 없이, 그 학생의 다음 태블릿 입력 때 닫는다 (조회는 판정이 알아서 누락으로 본다)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentVisitService {

    /** 등원 직후 같은 PIN을 다시 누르면 하원하지 않고 "방금 등원했어요"만 보여 준다 */
    public static final Duration TOO_SOON = Duration.ofMinutes(2);

    private final StudentVisitRepository visitRepository;
    private final StudentService studentService;
    private final StoreService storeService;
    private final StudentClosedPeriodChecker closedPeriodChecker;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * 태블릿 PIN 조회: 이 학생이 지금 할 일. 열린 방문이 오늘 것이면 하원, 아니면 등원.
     * 등원 2분 안이면 D007 (기록하지 않음)
     */
    public VisitAction nextAction(Long studentId) {
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<StudentVisit> open = currentOpen(studentId, now);
        if (open.isEmpty()) {
            return VisitAction.CHECK_IN;
        }
        requireNotTooSoon(open.get(), now);
        return VisitAction.CHECK_OUT;
    }

    /**
     * 태블릿 확정. 조회 뒤 상태가 바뀌었으면(다른 태블릿에서 먼저 등원 등) 다시 입력하게 한다:
     * 등원하려는데 방금 등원했으면 D007, 그 밖의 어긋남은 D006
     */
    @Transactional
    public VisitResultResponse confirmAtKiosk(Long storeId, Long deviceId, Long studentId, VisitAction action) {
        Student student = studentService.lockStudentEntity(storeId, studentId);
        student.requireActive();
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<StudentVisit> open = closeStaleAndFindOpen(studentId, now);

        StudentVisit visit;
        if (action == VisitAction.CHECK_IN) {
            if (open.isPresent()) {
                requireNotTooSoon(open.get(), now);
                throw new BusinessException(ErrorCode.KIOSK_CONFIRM_EXPIRED);
            }
            try {
                visit = visitRepository.saveAndFlush(StudentVisit.checkInAtKiosk(student.getStore(), student, deviceId, now));
            } catch (DataIntegrityViolationException e) {
                // 학생 행 락으로 막히지만, 열린 방문 1개 유니크가 마지막 방어선
                throw new BusinessException(ErrorCode.KIOSK_TOO_SOON);
            }
        } else {
            visit = open.orElseThrow(() -> new BusinessException(ErrorCode.KIOSK_CONFIRM_EXPIRED));
            requireNotTooSoon(visit, now);
            visit.checkOut(now);
        }
        // 그날 첫 출석이 되면 포인트 적립 (같은 트랜잭션, 학생 행 락 안)
        events.publishEvent(new StudentAttendanceChangedEvent(storeId, studentId, now.toLocalDate(), visit.getId()));
        return new VisitResultResponse(studentId, student.getName(), action, now, visit.getId());
    }

    @Transactional
    public StudentVisitResponse addManually(Long storeId, Long userId, StudentVisitRequest request) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, request.studentId());
        student.requireActive();
        closedPeriodChecker.requireOpen(storeId, request.checkInAt().toLocalDate());
        LocalDateTime now = LocalDateTime.now(clock);
        StudentVisit visit = visitRepository.save(StudentVisit.addManually(student.getStore(), student,
                request.checkInAt(), request.checkOutAt(), userId, now));
        changed(storeId, visit, visit.getEffectiveCheckInAt());
        return StudentVisitResponse.of(visit, now);
    }

    @Transactional
    public StudentVisitResponse correct(Long storeId, Long visitId, Long userId, StudentVisitCorrectionRequest request) {
        storeService.requireAcademy(storeId);
        StudentVisit visit = lockedVisit(storeId, visitId);
        LocalDateTime before = visit.getEffectiveCheckInAt();
        closedPeriodChecker.requireOpen(storeId, before.toLocalDate(), request.checkInAt().toLocalDate());
        LocalDateTime now = LocalDateTime.now(clock);
        visit.correct(request.checkInAt(), request.checkOutAt(), userId, now);
        visitRepository.flush();
        changed(storeId, visit, before);
        if (!before.toLocalDate().equals(visit.getEffectiveCheckInAt().toLocalDate())) {
            changed(storeId, visit, visit.getEffectiveCheckInAt());
        }
        return StudentVisitResponse.of(visit, now);
    }

    @Transactional
    public StudentVisitResponse voidVisit(Long storeId, Long visitId, Long userId) {
        storeService.requireAcademy(storeId);
        StudentVisit visit = lockedVisit(storeId, visitId);
        closedPeriodChecker.requireOpen(storeId, visit.getEffectiveCheckInAt().toLocalDate());
        LocalDateTime now = LocalDateTime.now(clock);
        visit.voidBy(userId, now);
        visitRepository.flush();
        changed(storeId, visit, visit.getEffectiveCheckInAt());
        return StudentVisitResponse.of(visit, now);
    }

    /** 하원 기록 없이 남은 방문을 닫는다 (학생 월 마감에서, 학생 행을 잠근 뒤) */
    @Transactional
    public void closeForgottenVisit(Long studentId, LocalDateTime now) {
        closeStaleAndFindOpen(studentId, now);
    }

    // 원장 수정으로 출석 횟수가 바뀌었을 수 있다 → 포인트를 다시 맞춘다
    private void changed(Long storeId, StudentVisit visit, LocalDateTime at) {
        events.publishEvent(new StudentAttendanceChangedEvent(storeId, visit.getStudent().getId(), at.toLocalDate(), null));
    }

    // 학생 행 락 → 방문 행 락 순서 (태블릿 확정과 같은 순서). 다른 학원의 기록이면 404
    private StudentVisit lockedVisit(Long storeId, Long visitId) {
        Long studentId = visitRepository.findStudentId(visitId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_VISIT_NOT_FOUND));
        studentService.lockStudentEntity(storeId, studentId);
        return visitRepository.findByIdAndStoreIdForUpdate(visitId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_VISIT_NOT_FOUND));
    }

    // 오늘 등원한 열린 방문 (어제 이전에 열린 채 남은 것은 하원 누락이라 없는 것으로 본다)
    private Optional<StudentVisit> currentOpen(Long studentId, LocalDateTime now) {
        return visitRepository.findOpen(studentId)
                .filter(v -> !StudentSessionPolicy.isMissedCheckOut(v.toSpan(), now));
    }

    // 하원 누락 방문을 닫고(열린 방문 유니크를 비움) 오늘 열린 방문을 돌려준다
    private Optional<StudentVisit> closeStaleAndFindOpen(Long studentId, LocalDateTime now) {
        Optional<StudentVisit> open = visitRepository.findOpen(studentId);
        if (open.isPresent() && StudentSessionPolicy.isMissedCheckOut(open.get().toSpan(), now)) {
            open.get().closeMissedCheckOut();
            // Hibernate는 INSERT를 UPDATE보다 먼저 보내므로, 새 등원을 넣기 전에 닫힘을 먼저 반영한다
            visitRepository.flush();
            return Optional.empty();
        }
        return open;
    }

    private static void requireNotTooSoon(StudentVisit open, LocalDateTime now) {
        if (now.isBefore(open.getCheckInAt().plus(TOO_SOON))) {
            throw new BusinessException(ErrorCode.KIOSK_TOO_SOON);
        }
    }

    /** 학생 파기 배치 5단계: 그 학생의 방문 기록 전부 (무효 처리한 것 포함) */
    @Transactional
    public void deleteAllOfStudent(Long studentId) {
        visitRepository.deleteAllOfStudent(studentId);
    }
}
