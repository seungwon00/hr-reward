package com.seungwon.hrreward.closing.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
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

/**
 * 마감 시점의 직원별 근태 요약 스냅샷. 한 번 저장하면 바꾸지 않는다 (모든 컬럼 updatable = false).
 * 보상 판정은 이 값만 입력으로 쓴다.
 */
@Getter
@Entity
@Table(name = "attendance_closing_summaries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttendanceClosingSummary extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "closing_id", nullable = false, updatable = false)
    private AttendanceClosing closing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_member_id", nullable = false, updatable = false)
    private StoreMember member;

    @Enumerated(EnumType.STRING)
    @Column(name = "member_status", nullable = false, length = 20, updatable = false)
    private StoreMemberStatus memberStatus;

    @Column(name = "schedule_count", nullable = false, updatable = false)
    private int scheduleCount;

    @Column(name = "work_day_count", nullable = false, updatable = false)
    private int workDayCount;

    @Column(name = "work_minutes", nullable = false, updatable = false)
    private int workMinutes;

    @Column(name = "late_count", nullable = false, updatable = false)
    private int lateCount;

    @Column(name = "early_leave_count", nullable = false, updatable = false)
    private int earlyLeaveCount;

    @Column(name = "absent_count", nullable = false, updatable = false)
    private int absentCount;

    @Column(name = "missing_clock_out_count", nullable = false, updatable = false)
    private int missingClockOutCount;

    @Column(name = "unscheduled_count", nullable = false, updatable = false)
    private int unscheduledCount;

    @Column(name = "swap_sent_count", nullable = false, updatable = false)
    private int swapSentCount;

    @Column(name = "swap_taken_count", nullable = false, updatable = false)
    private int swapTakenCount;

    @Column(name = "swap_covered_count", nullable = false, updatable = false)
    private int swapCoveredCount;

    private AttendanceClosingSummary(AttendanceClosing closing, StoreMember member, AttendanceTally tally) {
        this.closing = closing;
        this.member = member;
        this.memberStatus = member.getStatus();
        this.scheduleCount = tally.scheduleCount();
        this.workDayCount = tally.workDayCount();
        this.workMinutes = tally.workMinutes();
        this.lateCount = tally.lateCount();
        this.earlyLeaveCount = tally.earlyLeaveCount();
        this.absentCount = tally.absentCount();
        this.missingClockOutCount = tally.missingClockOutCount();
        this.unscheduledCount = tally.unscheduledCount();
        this.swapSentCount = tally.swapSentCount();
        this.swapTakenCount = tally.swapTakenCount();
        this.swapCoveredCount = tally.swapCoveredCount();
    }

    public static AttendanceClosingSummary snapshot(AttendanceClosing closing, StoreMember member, AttendanceTally tally) {
        return new AttendanceClosingSummary(closing, member, tally);
    }

    public AttendanceTally toTally() {
        return new AttendanceTally(scheduleCount, workDayCount, workMinutes, lateCount, earlyLeaveCount,
                absentCount, missingClockOutCount, unscheduledCount, swapSentCount, swapTakenCount, swapCoveredCount);
    }
}
