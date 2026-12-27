package com.seungwon.hrreward.studentattendance.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.PlannedSession;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentStatus;
import com.seungwon.hrreward.student.service.SessionPlanService;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.AttendanceNotice;
import com.seungwon.hrreward.studentattendance.domain.AttendanceNoticeType;
import com.seungwon.hrreward.studentattendance.domain.SessionMarkType;
import com.seungwon.hrreward.studentattendance.dto.request.SessionMarkRequest;
import com.seungwon.hrreward.studentattendance.dto.response.AttendanceNoticeResponse;
import com.seungwon.hrreward.studentattendance.repository.AttendanceNoticeRepository;
import com.seungwon.hrreward.studentattendance.repository.StudentSessionMarkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 보호자 출석 연락 (보호자 → 학원, 설계 academy.md 5.7). 보호자 권한 확인은 부르는 쪽(GuardianChildService)이 한다.
 * <ul>
 *   <li>보내기: 수강 중인 학생, 오늘~30일 뒤, 그날 그 학생 수업이 있을 때. 같은 학생·날짜·종류의 처리 전 연락은 1개</li>
 *   <li>확인: 결석해요는 그날 회차를 사유 결석(EXCUSED)으로 — 기존 원장 표시와 같은 경로(마감된 달이면 막힘, 출석 인정 표시가
 *       있는 회차는 덮지 않음). 늦어요·일찍 가요는 판정을 바꾸지 않고 "미리 연락함"만 남는다</li>
 *   <li>강사는 담당 수업 학생의 연락만 본다 (처리는 원장·실장)</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttendanceNoticeService {

    /** 보호자·학생 상세 목록: 날짜가 오늘보다 이만큼 앞인 것부터 */
    static final int HISTORY_DAYS = 60;
    static final String EXCUSED_MEMO = "보호자 결석 연락 확인";

    private final AttendanceNoticeRepository noticeRepository;
    private final StudentSessionMarkRepository markRepository;
    private final SessionMarkService markService;
    private final StudentService studentService;
    private final SessionPlanService sessionPlanService;
    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final Clock clock;

    // ---------------- 보호자 ----------------

    @Transactional
    public AttendanceNoticeResponse send(Long storeId, Long studentId, Long guardianUserId, AttendanceNoticeType type,
                                         LocalDate date) {
        Student student = studentService.lockStudentEntity(storeId, studentId);
        if (student.getStatus() != StudentStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.STUDENT_NOT_ACTIVE);
        }
        AttendanceNotice notice = AttendanceNotice.send(student, guardianUserId, type, date, LocalDate.now(clock));
        if (sessionPlanService.sessionsOf(storeId, studentId, date, date, null).isEmpty()) {
            throw new BusinessException(ErrorCode.STUDENT_SESSION_NOT_FOUND);
        }
        if (noticeRepository.existsPending(studentId, date, type)) {
            throw new BusinessException(ErrorCode.ATTENDANCE_NOTICE_DUPLICATE);
        }
        try {
            return AttendanceNoticeResponse.from(noticeRepository.saveAndFlush(notice));
        } catch (DataIntegrityViolationException e) {
            // 학생 행 락으로 막히지만, 처리 전 1개 UNIQUE가 마지막 방어선
            throw new BusinessException(ErrorCode.ATTENDANCE_NOTICE_DUPLICATE);
        }
    }

    /** 처리 전 연락 취소 (그 학생에 연결된 보호자 누구나) */
    @Transactional
    public AttendanceNoticeResponse cancel(Long storeId, Long studentId, Long noticeId) {
        studentService.lockStudentEntity(storeId, studentId);
        AttendanceNotice notice = noticeRepository.findByIdAndStudentId(noticeId, studentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTENDANCE_NOTICE_NOT_FOUND));
        notice.cancel(LocalDateTime.now(clock));
        return AttendanceNoticeResponse.from(notice);
    }

    /** 보호자가 보는 자녀의 연락: 날짜가 {@value #HISTORY_DAYS}일 전 이후인 것 */
    public List<AttendanceNoticeResponse> getOfChild(Long studentId) {
        return noticeRepository.findOfStudentFrom(studentId, LocalDate.now(clock).minusDays(HISTORY_DAYS)).stream()
                .map(AttendanceNoticeResponse::from).toList();
    }

    // ---------------- 원장·실장·강사 ----------------

    /** 그날 연락 (오늘 출석 화면). 강사는 그날 자기 담당 수업이 있는 학생 것만 */
    public List<AttendanceNoticeResponse> getOfDate(Long storeId, Long userId, LocalDate date) {
        storeService.requireAcademy(storeId);
        Long teacher = teacherFilter(storeId, userId);
        return noticeRepository.findByStoreAndDate(storeId, date).stream()
                .filter(n -> visibleTo(teacher, storeId, n))
                .map(AttendanceNoticeResponse::from).toList();
    }

    /** 학생 상세의 연락. 강사는 그 학생의 자기 담당 수업 날짜 것만 */
    public List<AttendanceNoticeResponse> getOfStudent(Long storeId, Long userId, Long studentId) {
        storeService.requireAcademy(storeId);
        Student student = studentService.getStudentEntity(storeId, studentId);
        Long teacher = teacherFilter(storeId, userId);
        return noticeRepository.findOfStudentFrom(student.getId(), LocalDate.now(clock).minusDays(HISTORY_DAYS))
                .stream()
                .filter(n -> visibleTo(teacher, storeId, n))
                .map(AttendanceNoticeResponse::from).toList();
    }

    /** 확인: 결석해요면 그날 회차를 사유 결석으로 (출석 인정 표시가 있는 회차는 그대로) */
    @Transactional
    public AttendanceNoticeResponse confirm(Long storeId, Long userId, Long noticeId) {
        AttendanceNotice notice = lockNotice(storeId, noticeId);
        notice.confirm(userId, LocalDateTime.now(clock));
        if (notice.excusesSessions()) {
            Long studentId = notice.getStudent().getId();
            for (PlannedSession session : sessionPlanService.sessionsOf(storeId, studentId, notice.getNoticeDate(),
                    notice.getNoticeDate(), null)) {
                boolean overridden = markRepository.findOne(studentId, session.scheduleId(), session.date())
                        .filter(m -> m.getType() == SessionMarkType.PRESENT_OVERRIDE).isPresent();
                if (!overridden) {
                    markService.mark(storeId, userId, new SessionMarkRequest(studentId, session.scheduleId(),
                            session.date(), SessionMarkType.EXCUSED, EXCUSED_MEMO));
                }
            }
        }
        return AttendanceNoticeResponse.from(notice);
    }

    @Transactional
    public AttendanceNoticeResponse reject(Long storeId, Long userId, Long noticeId) {
        AttendanceNotice notice = lockNotice(storeId, noticeId);
        notice.reject(userId, LocalDateTime.now(clock));
        return AttendanceNoticeResponse.from(notice);
    }

    // ---------------- 피드·파기 ----------------

    /** 보호자 피드: after 뒤에 처리된 연락, (처리 시각, id)가 (before, beforeId)보다 앞 */
    public List<AttendanceNotice> findDecided(Long studentId, LocalDateTime after, LocalDateTime before, Long beforeId,
                                              int limit) {
        return noticeRepository.findDecidedBetween(studentId, after, before, beforeId, PageRequest.of(0, limit));
    }

    public long countDecidedAfter(Long studentId, LocalDateTime after) {
        return noticeRepository.countDecidedAfter(studentId, after);
    }

    /** 학생 파기 배치: 그 학생의 연락 전부 */
    @Transactional
    public void deleteAllOfStudent(Long studentId) {
        noticeRepository.deleteAllOfStudent(studentId);
    }

    // 학생 행을 먼저 잠근 뒤 연락을 읽는다: 같은 연락을 동시에 처리·취소해도 한 번만 바뀐다
    private AttendanceNotice lockNotice(Long storeId, Long noticeId) {
        storeService.requireAcademy(storeId);
        Long studentId = noticeRepository.findStudentId(noticeId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTENDANCE_NOTICE_NOT_FOUND));
        studentService.lockStudentEntity(storeId, studentId);
        return noticeRepository.findByIdAndStudentId(noticeId, studentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTENDANCE_NOTICE_NOT_FOUND));
    }

    private Long teacherFilter(Long storeId, Long userId) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        return actor.role().isAtLeast(StoreRole.MANAGER) ? null : actor.memberId();
    }

    private boolean visibleTo(Long teacher, Long storeId, AttendanceNotice n) {
        return teacher == null || !sessionPlanService.sessionsOf(storeId, n.getStudent().getId(), n.getNoticeDate(),
                n.getNoticeDate(), teacher).isEmpty();
    }
}
