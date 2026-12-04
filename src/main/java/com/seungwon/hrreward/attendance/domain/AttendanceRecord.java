package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 출퇴근 기록 한 건. schedule이 없으면 일정 외 근무.
 * - 원본(clockInAt·clockOutAt): 버튼으로 찍은 시각. 한 번 기록하면 바꾸지 않는다. 나중에 추가한 기록(MANUAL)은 원본이 없다
 * - 반영(effectiveClockInAt·effectiveClockOutAt): 판정·집계에 쓰는 시각. 수정하면 이 값만 바뀐다
 * - missedClockOutAt: 시스템이 미퇴근으로 닫은 시각 (원본 기록 쪽 사실이라 수정해도 남는다)
 */
@Getter
@Entity
@Table(name = "attendance_records")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttendanceRecord extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_member_id", nullable = false)
    private StoreMember member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id")
    private WorkSchedule schedule;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20, updatable = false)
    private AttendanceSource source;

    // 원본 출근 시각. MANUAL이면 null
    @Column(name = "clock_in_at", updatable = false)
    private LocalDateTime clockInAt;

    // 원본 퇴근 시각. 퇴근 버튼으로 한 번만 채운다
    @Column(name = "clock_out_at")
    private LocalDateTime clockOutAt;

    @Column(name = "missed_clock_out_at")
    private LocalDateTime missedClockOutAt;

    @Column(name = "effective_clock_in_at", nullable = false)
    private LocalDateTime effectiveClockInAt;

    @Column(name = "effective_clock_out_at")
    private LocalDateTime effectiveClockOutAt;

    // 사장님·매니저가 다른 직원의 이 기록을 직접 고치거나 되돌리거나 추가한 마지막 시각.
    // 값이 있으면 직원 본인의 수정은 매장 모드와 관계없이 승인 요청이 된다
    @Column(name = "manager_reviewed_at")
    private LocalDateTime managerReviewedAt;

    @Column(name = "voided_at")
    private LocalDateTime voidedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voided_by")
    private User voidedBy;

    // 출근(추가) 시점의 매장 허용 시간 스냅샷. 지각·조퇴 판정은 이 값으로 한다
    @Column(name = "late_grace_minutes", nullable = false, updatable = false)
    private int lateGraceMinutes;

    @Column(name = "early_leave_grace_minutes", nullable = false, updatable = false)
    private int earlyLeaveGraceMinutes;

    // 열린 기록이면 store_member_id (DB 생성 컬럼). UNIQUE로 직원당 열린 기록 1개를 보장한다
    @Column(name = "open_member_id", unique = true, insertable = false, updatable = false)
    private Long openMemberId;

    // 무효가 아니면 schedule_id (DB 생성 컬럼). UNIQUE로 일정당 유효한 기록 1개를 보장한다
    @Getter(AccessLevel.NONE)
    @Column(name = "active_schedule_id", unique = true, insertable = false, updatable = false)
    private Long activeScheduleId;

    private AttendanceRecord(StoreMember member, WorkSchedule schedule, AttendanceSource source,
                             LocalDateTime clockInAt, LocalDateTime clockOutAt) {
        this.store = member.getStore();
        this.member = member;
        this.schedule = schedule;
        this.source = source;
        this.clockInAt = source == AttendanceSource.PUNCH ? clockInAt : null;
        this.effectiveClockInAt = clockInAt;
        this.effectiveClockOutAt = clockOutAt;
        this.lateGraceMinutes = member.getStore().getLateGraceMinutes();
        this.earlyLeaveGraceMinutes = member.getStore().getEarlyLeaveGraceMinutes();
    }

    // schedule이 null이면 일정 외 근무
    public static AttendanceRecord clockIn(StoreMember member, WorkSchedule schedule, LocalDateTime now) {
        return new AttendanceRecord(member, schedule, AttendanceSource.PUNCH, now, null);
    }

    /**
     * 출근 버튼을 깜빡한 근무를 나중에 추가한다. 원본은 비워 두고 반영 시각만 둔다.
     * 허용 시간은 추가하는 시점의 매장 설정으로 스냅샷한다. 시각 검증은 CorrectionPolicy로 먼저 한다
     */
    public static AttendanceRecord add(StoreMember member, WorkSchedule schedule,
                                       LocalDateTime clockInAt, LocalDateTime clockOutAt) {
        return new AttendanceRecord(member, schedule, AttendanceSource.MANUAL, clockInAt, clockOutAt);
    }

    public void clockOut(LocalDateTime now) {
        if (!isOpen()) {
            throw new BusinessException(ErrorCode.NOT_CLOCKED_IN);
        }
        if (isExpired(now)) {
            throw new BusinessException(ErrorCode.CLOCK_OUT_EXPIRED);
        }
        this.clockOutAt = now;
        this.effectiveClockOutAt = now;
    }

    // 퇴근 누락(만료 후 다음 출근, 출근 중 퇴사)으로 시스템이 닫는다. 원본 clockOutAt은 비워 둔 채 별도 시각만 남긴다
    public void markMissedClockOut(LocalDateTime now) {
        if (!isOpen()) {
            throw new BusinessException(ErrorCode.NOT_CLOCKED_IN);
        }
        this.missedClockOutAt = now;
    }

    /** 반영 시각만 바꾼다. 원본은 그대로. 시각 검증은 CorrectionPolicy로 먼저 한다 */
    public void correct(LocalDateTime clockInAt, LocalDateTime clockOutAt, LocalDateTime now) {
        requireNotVoided();
        if (isWorking(now)) {
            throw new BusinessException(ErrorCode.CORRECTION_RECORD_IN_PROGRESS);
        }
        this.effectiveClockInAt = clockInAt;
        this.effectiveClockOutAt = clockOutAt;
    }

    // 사장님·매니저가 다른 직원의 기록을 직접 고치거나 되돌리거나 추가했다
    public void markManagerReviewed(LocalDateTime now) {
        this.managerReviewedAt = now;
    }

    /**
     * 되돌리기. 버튼으로 찍은 기록은 원본 시각으로, 나중에 추가한 기록은 무효 처리한다(행과 이력은 남는다).
     * 원본이 퇴근 전이면(퇴근 가능 시간이 지난 미퇴근) 다시 열리지 않게 시스템 미퇴근으로 닫는다.
     * 그 사이 같은 직원이 새로 출근했을 수 있어서, 다시 열면 열린 기록이 두 개가 된다
     */
    public void revert(User actor, LocalDateTime now) {
        requireNotVoided();
        if (source == AttendanceSource.MANUAL) {
            this.voidedAt = now;
            this.voidedBy = actor;
            return;
        }
        if (!isCorrected()) {
            throw new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_CORRECTED);
        }
        this.effectiveClockInAt = clockInAt;
        this.effectiveClockOutAt = clockOutAt;
        if (clockOutAt == null && missedClockOutAt == null) {
            this.missedClockOutAt = now;
        }
    }

    public boolean isOpen() {
        return effectiveClockOutAt == null && missedClockOutAt == null && voidedAt == null;
    }

    public boolean isVoided() {
        return voidedAt != null;
    }

    // 수정됨: 나중에 추가했거나, 반영 시각이 원본과 다르다
    public boolean isCorrected() {
        return source == AttendanceSource.MANUAL
                || !Objects.equals(effectiveClockInAt, clockInAt)
                || !Objects.equals(effectiveClockOutAt, clockOutAt);
    }

    public boolean isManagerReviewed() {
        return managerReviewedAt != null;
    }

    // 지금 근무 중(열려 있고 퇴근 가능 시간 이내)인지. 근무 중인 기록은 퇴근한 뒤에 고친다
    public boolean isWorking(LocalDateTime now) {
        return isOpen() && !isExpired(now);
    }

    // 퇴근 가능 시간이 지났는지: 일정이 있으면 종료 + 6시간, 일정 외 근무면 출근 + 16시간
    public boolean isExpired(LocalDateTime now) {
        return WorkStatusPolicy.isClockOutExpired(schedule != null ? schedule.getEndAt() : null, effectiveClockInAt, now);
    }

    // 귀속일: 일정이 있으면 일정 시작일, 일정 외 근무면 (반영된) 출근일
    public LocalDate attributedDate() {
        return attributedDate(schedule, effectiveClockInAt);
    }

    public static LocalDate attributedDate(WorkSchedule schedule, LocalDateTime clockInAt) {
        return schedule != null ? schedule.getStartAt().toLocalDate() : clockInAt.toLocalDate();
    }

    // 판정은 반영된 시각과 기록에 저장한 허용 시간으로 한다
    public WorkStatusPolicy.Punch toPunch() {
        return new WorkStatusPolicy.Punch(effectiveClockInAt, effectiveClockOutAt, missedClockOutAt,
                new WorkStatusPolicy.Grace(lateGraceMinutes, earlyLeaveGraceMinutes));
    }

    private void requireNotVoided() {
        if (isVoided()) {
            throw new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_FOUND);
        }
    }
}
