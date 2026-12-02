package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.time.LocalDateTime;

/**
 * 출퇴근 기록 한 건. clockInAt·clockOutAt은 원본 시각이라 한 번 기록하면 바꾸지 않는다
 * (2차 수정 기능은 별도 수정 요청에 승인된 값을 두고 원본은 남긴다).
 * schedule이 없으면 일정 외 근무.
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
    @JoinColumn(name = "schedule_id", unique = true)
    private WorkSchedule schedule;

    @Column(name = "clock_in_at", nullable = false, updatable = false)
    private LocalDateTime clockInAt;

    @Column(name = "clock_out_at")
    private LocalDateTime clockOutAt;

    @Column(name = "missed_clock_out_at")
    private LocalDateTime missedClockOutAt;

    // 출근 시점의 매장 허용 시간 스냅샷. 지각·조퇴 판정은 이 값으로 한다
    @Column(name = "late_grace_minutes", nullable = false, updatable = false)
    private int lateGraceMinutes;

    @Column(name = "early_leave_grace_minutes", nullable = false, updatable = false)
    private int earlyLeaveGraceMinutes;

    // 열린 기록이면 store_member_id (DB 생성 컬럼). UNIQUE로 직원당 열린 기록 1개를 보장한다
    @Column(name = "open_member_id", unique = true, insertable = false, updatable = false)
    private Long openMemberId;

    private AttendanceRecord(StoreMember member, WorkSchedule schedule, LocalDateTime clockInAt) {
        this.store = member.getStore();
        this.member = member;
        this.schedule = schedule;
        this.clockInAt = clockInAt;
        this.lateGraceMinutes = member.getStore().getLateGraceMinutes();
        this.earlyLeaveGraceMinutes = member.getStore().getEarlyLeaveGraceMinutes();
    }

    // schedule이 null이면 일정 외 근무
    public static AttendanceRecord clockIn(StoreMember member, WorkSchedule schedule, LocalDateTime now) {
        return new AttendanceRecord(member, schedule, now);
    }

    public void clockOut(LocalDateTime now) {
        if (!isOpen()) {
            throw new BusinessException(ErrorCode.NOT_CLOCKED_IN);
        }
        if (isExpired(now)) {
            throw new BusinessException(ErrorCode.CLOCK_OUT_EXPIRED);
        }
        this.clockOutAt = now;
    }

    // 퇴근 누락(만료 후 다음 출근, 출근 중 퇴사)으로 시스템이 닫는다. 원본 clockOutAt은 비워 둔 채 별도 시각만 남긴다
    public void markMissedClockOut(LocalDateTime now) {
        if (!isOpen()) {
            throw new BusinessException(ErrorCode.NOT_CLOCKED_IN);
        }
        this.missedClockOutAt = now;
    }

    public boolean isOpen() {
        return clockOutAt == null && missedClockOutAt == null;
    }

    // 퇴근 가능 시간이 지났는지: 일정이 있으면 종료 + 6시간, 일정 외 근무면 출근 + 16시간
    public boolean isExpired(LocalDateTime now) {
        return WorkStatusPolicy.isClockOutExpired(schedule != null ? schedule.getEndAt() : null, clockInAt, now);
    }

    public WorkStatusPolicy.Punch toPunch() {
        return new WorkStatusPolicy.Punch(clockInAt, clockOutAt, missedClockOutAt,
                new WorkStatusPolicy.Grace(lateGraceMinutes, earlyLeaveGraceMinutes));
    }
}
