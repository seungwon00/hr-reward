package com.seungwon.hrreward.closing.domain;

import com.seungwon.hrreward.attendance.domain.WorkStatus;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * 직원 한 명의 기간 근태 집계. 마감 미리보기와 스냅샷이 같은 계산을 쓴다.
 * 미퇴근은 실근무 0분으로 보고 횟수만 센다. 지각은 미퇴근이어도 센다 (출근 시각으로 판정되므로).
 * 대타 건수(보냄·받음·완료)는 근무 항목만으로는 알 수 없어 {@link #withSwaps}로 붙인다
 */
public record AttendanceTally(
        int scheduleCount,
        int workDayCount,
        int workMinutes,
        int lateCount,
        int earlyLeaveCount,
        int absentCount,
        int missingClockOutCount,
        int unscheduledCount,
        int swapSentCount,
        int swapTakenCount,
        int swapCoveredCount
) {

    /** 대타 건수 (기간에 귀속된 일정의 확정 대타 기준) */
    public record Swaps(int sent, int taken, int covered) {
        public static final Swaps NONE = new Swaps(0, 0, 0);
    }

    public AttendanceTally withSwaps(Swaps swaps) {
        return new AttendanceTally(scheduleCount, workDayCount, workMinutes, lateCount, earlyLeaveCount, absentCount,
                missingClockOutCount, unscheduledCount, swaps.sent(), swaps.taken(), swaps.covered());
    }

    /**
     * 근무 항목 1건 (일정 1건 또는 일정 외 출근 1건).
     * day: 귀속일 (일정 시작일, 일정 외 근무는 출근일). workMinutes: 퇴근 완료일 때만 값이 있다
     */
    public record Item(LocalDate day, boolean scheduled, boolean clockedIn, WorkStatus status,
                       boolean late, boolean earlyLeave, Long workMinutes) {
    }

    public static AttendanceTally of(Collection<Item> items) {
        int scheduleCount = 0;
        long workMinutes = 0;
        int late = 0;
        int earlyLeave = 0;
        int absent = 0;
        int missing = 0;
        int unscheduled = 0;
        Set<LocalDate> workDays = new HashSet<>();
        for (Item item : items) {
            if (item.scheduled()) {
                scheduleCount++;
            } else {
                unscheduled++;
            }
            if (item.clockedIn()) {
                workDays.add(item.day());
            }
            if (item.late()) {
                late++;
            }
            if (item.earlyLeave()) {
                earlyLeave++;
            }
            if (item.status() == WorkStatus.ABSENT) {
                absent++;
            }
            if (item.status() == WorkStatus.MISSING_CLOCK_OUT) {
                missing++;
            }
            if (item.workMinutes() != null) {
                workMinutes += item.workMinutes();
            }
        }
        return new AttendanceTally(scheduleCount, workDays.size(), Math.toIntExact(workMinutes), late, earlyLeave,
                absent, missing, unscheduled, 0, 0, 0);
    }
}
