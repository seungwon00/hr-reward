package com.seungwon.hrreward.guardian.service;

import com.seungwon.hrreward.coupon.service.CouponService;
import com.seungwon.hrreward.guardian.domain.GuardianLink;
import com.seungwon.hrreward.guardian.dto.response.ChildAttendanceResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildConsentFormResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildCouponResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildPointsResponse;
import com.seungwon.hrreward.guardian.dto.response.GuardianChildResponse;
import com.seungwon.hrreward.student.domain.ConsentForm;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentStatus;
import com.seungwon.hrreward.student.service.AcademySettingsService;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import com.seungwon.hrreward.studentattendance.domain.AttendanceNoticeType;
import com.seungwon.hrreward.studentattendance.dto.response.AttendanceNoticeResponse;
import com.seungwon.hrreward.studentattendance.service.AttendanceNoticeService;
import com.seungwon.hrreward.studentattendance.service.StudentAttendanceQueryService;
import com.seungwon.hrreward.studentpoint.service.StudentPointService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 학부모가 보는 자녀 정보와 앱 동의·철회 (설계 6.4). 학부모는 쓰기 권한이 없다: 조회, 앱 동의·철회, 연결 해제만.
 * 모든 조회는 {@link GuardianAuthService}로 연결을 확인한 자녀만, 응답에는 그 자녀 것만 담는다.
 * 생년월일·만 나이는 보호자에게도 내려 주지 않는다 (보호자는 이미 알고, 화면에 쓸 곳이 없다 — 최소 제공)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuardianChildService {

    private final GuardianAuthService guardianAuth;
    private final GuardianFeedService feedService;
    private final StudentService studentService;
    private final StudentAttendanceQueryService attendanceQueryService;
    private final StudentPointService pointService;
    private final CouponService couponService;
    private final AcademySettingsService settingsService;
    private final AttendanceNoticeService noticeService;
    private final Clock clock;

    /** 연결된 자녀 (연결한 순). 동의를 철회한 자녀는 상태·파기 예정일만, 보관 기간이 지난 자녀는 빠진다 */
    public List<GuardianChildResponse> getChildren(Long userId) {
        return guardianAuth.retainedLinks(userId).stream().map(this::toChild).toList();
    }

    public GuardianChildResponse getChild(Long userId, Long studentId) {
        return toChild(guardianAuth.requireLinked(userId, studentId));
    }

    /** @param month 비우면 이번 달 */
    public ChildAttendanceResponse getAttendance(Long userId, Long studentId, YearMonth month) {
        return attendanceOf(guardianAuth.requireViewable(userId, studentId).getStudent(), month);
    }

    public ChildPointsResponse getPoints(Long userId, Long studentId) {
        return pointsOf(guardianAuth.requireViewable(userId, studentId).getStudent());
    }

    public List<ChildCouponResponse> getCoupons(Long userId, Long studentId) {
        return couponsOf(guardianAuth.requireViewable(userId, studentId).getStudent());
    }

    // ---- 보호자·학생 본인이 같은 본문을 본다 (학생 본인은 StudentSelfService). 볼 수 있는지는 부르는 쪽이 확인한다 ----

    /** @param month 비우면 이번 달 */
    public ChildAttendanceResponse attendanceOf(Student student, YearMonth month) {
        YearMonth target = month == null ? YearMonth.now(clock) : month;
        return ChildAttendanceResponse.from(
                attendanceQueryService.getMonthForGuardian(student.getStore().getId(), student.getId(), target));
    }

    public ChildPointsResponse pointsOf(Student student) {
        return ChildPointsResponse.from(pointService.getPoints(student.getStore().getId(), student.getId()));
    }

    public List<ChildCouponResponse> couponsOf(Student student) {
        return couponService.getStudentCoupons(student.getStore().getId(), student.getId()).stream()
                .map(ChildCouponResponse::from).toList();
    }

    /** 수강 중인 학생의 오늘 등원·하원. 수강 중이 아니면 null */
    public GuardianChildResponse.Today todayOf(Student student) {
        return student.getStatus() == StudentStatus.ACTIVE ? today(student) : null;
    }

    public ChildConsentFormResponse getConsentForm(Long userId, Long studentId) {
        Student student = guardianAuth.requireViewable(userId, studentId).getStudent();
        return consentForm(userId, student);
    }

    /** 앱 동의 (서면 동의의 보강, 설계 8.2): 수강 중인 자녀만, 화면에 보여 준 문안이 지금 버전일 때만 */
    @Transactional
    public ChildConsentFormResponse grantConsent(Long userId, Long studentId, String consentVersion) {
        Student student = guardianAuth.requireViewable(userId, studentId).getStudent();
        studentService.grantByGuardian(student.getStore().getId(), studentId, userId, consentVersion);
        return consentForm(userId, student);
    }

    /**
     * 앱 철회: 즉시 사용 중지(PIN·적립·상세 조회)하고 생년월일을 비운다. 파기는 유예 뒤
     * (그 사이 원장이 서면 동의를 다시 기록하면 되살아난다). 연결된 다른 보호자의 피드에도 철회가 보인다
     */
    @Transactional
    public GuardianChildResponse withdrawConsent(Long userId, Long studentId) {
        GuardianLink link = guardianAuth.requireViewable(userId, studentId);
        studentService.withdrawByGuardian(link.getStudent().getStore().getId(), studentId, userId);
        return toChild(link);
    }

    private ChildConsentFormResponse consentForm(Long userId, Student student) {
        ChildConsentFormResponse.MyConsent mine = studentService.latestAppGrant(student.getId(), userId)
                .map(c -> new ChildConsentFormResponse.MyConsent(c.getConsentVersion(), c.getOccurredAt(),
                        ConsentForm.CURRENT_VERSION.equals(c.getConsentVersion())))
                .orElse(null);
        Long storeId = student.getStore().getId();
        return new ChildConsentFormResponse(student.getId(), student.getName(), student.getStore().getName(),
                ConsentForm.CURRENT_VERSION, settingsService.getOrDefault(storeId).getRetentionDaysAfterLeave(),
                StudentService.APP_WITHDRAWAL_GRACE_DAYS, mine);
    }

    private GuardianChildResponse toChild(GuardianLink link) {
        Student student = link.getStudent();
        long unread = feedService.unreadCount(link);
        if (!GuardianAuthService.isViewable(student.getStatus())) {
            return new GuardianChildResponse(student.getId(), student.getName(), student.getStore().getId(),
                    student.getStore().getName(), student.getStatus(),
                    student.isConsentWithdrawn() ? student.getPurgeAfter() : null, null, null, unread);
        }
        return new GuardianChildResponse(student.getId(), student.getName(), student.getStore().getId(),
                student.getStore().getName(), student.getStatus(), null, student.getPointBalance(),
                todayOf(student), unread);
    }

    private GuardianChildResponse.Today today(Student student) {
        List<StudentVisit> visits = attendanceQueryService.visitsOn(student.getId(), LocalDate.now(clock));
        StudentVisit last = visits.isEmpty() ? null : visits.getLast();
        return new GuardianChildResponse.Today(last == null ? null : last.getEffectiveCheckInAt(),
                last == null ? null : last.getEffectiveCheckOutAt(),
                attendanceQueryService.isInAcademyNow(student.getId()));
    }

    // ---------------- 출석 연락 (보호자 → 학원) ----------------

    /** 자녀의 출석 연락 (최근 60일 날짜부터). 동의 철회·보관 기간이 지난 자녀는 404 */
    public List<AttendanceNoticeResponse> getNotices(Long userId, Long studentId) {
        guardianAuth.requireViewable(userId, studentId);
        return noticeService.getOfChild(studentId);
    }

    /** 결석해요·늦어요·일찍 가요 보내기. 수강 중인 자녀만 (퇴원한 자녀는 409) */
    @Transactional
    public AttendanceNoticeResponse sendNotice(Long userId, Long studentId, AttendanceNoticeType type,
                                               LocalDate date) {
        GuardianLink link = guardianAuth.requireViewable(userId, studentId);
        return noticeService.send(link.getStudent().getStore().getId(), studentId, userId, type, date);
    }

    /** 처리 전 연락 취소. 그 자녀에 연결된 보호자 누구나 */
    @Transactional
    public AttendanceNoticeResponse cancelNotice(Long userId, Long studentId, Long noticeId) {
        GuardianLink link = guardianAuth.requireViewable(userId, studentId);
        return noticeService.cancel(link.getStudent().getStore().getId(), studentId, noticeId);
    }
}
