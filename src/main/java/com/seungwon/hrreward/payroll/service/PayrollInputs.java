package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.payroll.domain.ScheduledShift;
import com.seungwon.hrreward.payroll.domain.WorkedShift;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 근무 항목(WorkItemResponse, 지금 기준 판정)을 계산 엔진 입력으로 바꾼다. 한 직원의 항목만 넘긴다.
 * - 퇴근 완료: 분 단위로 자른 반영 출퇴근. 차감 휴게 = 체류 - 실근무 → 실근무가 WorkStatusPolicy와 같다
 * - 퇴근 누락: 일정이 있으면 일정 종료까지 추정, 일정 외 근무면 0 (귀속일이 그 달인 건수만 센다)
 * - 근무 중: 아직 끝나지 않아 빼고, 결근·출근 전은 일한 시간 없이 주휴 판정에만 쓴다
 */
final class PayrollInputs {

    record Converted(List<WorkedShift> worked, List<ScheduledShift> scheduled, int unscheduledMissingClockOuts) {
    }

    private PayrollInputs() {
    }

    static Converted from(List<WorkItemResponse> items, YearMonth month) {
        List<WorkedShift> worked = new ArrayList<>();
        List<ScheduledShift> scheduled = new ArrayList<>();
        int unscheduledMissing = 0;
        for (WorkItemResponse item : items) {
            LocalDate attributed = attributedDate(item);
            if (item.scheduleId() != null) {
                scheduled.add(new ScheduledShift(attributed, scheduledMinutes(item), attendance(item)));
            }
            switch (item.status()) {
                case COMPLETED -> completed(item, attributed).ifPresent(worked::add);
                case MISSING_CLOCK_OUT -> {
                    if (item.scheduleId() == null) {
                        if (YearMonth.from(attributed).equals(month)) {
                            unscheduledMissing++;
                        }
                    } else {
                        WorkedShift.estimateMissingClockOut(attributed, minute(item.clockInAt()),
                                item.scheduledStartAt(), item.scheduledEndAt(), item.breakMinutes())
                                .ifPresent(worked::add);
                    }
                }
                default -> {
                    // 근무 중·출근 전·결근: 일한 시간 없음
                }
            }
        }
        return new Converted(worked, scheduled, unscheduledMissing);
    }

    // 귀속일: 일정 시작일, 일정 외 근무는 출근일 (마감 집계와 같음)
    static LocalDate attributedDate(WorkItemResponse item) {
        return (item.scheduledStartAt() != null ? item.scheduledStartAt() : item.clockInAt()).toLocalDate();
    }

    private static Optional<WorkedShift> completed(WorkItemResponse item, LocalDate attributed) {
        LocalDateTime in = minute(item.clockInAt());
        LocalDateTime out = minute(item.clockOutAt());
        long stay = Duration.between(in, out).toMinutes();
        if (stay <= 0) {
            return Optional.empty();
        }
        long work = item.workMinutes() == null ? stay : item.workMinutes();
        long breakMinutes = Math.min(stay, Math.max(0, stay - work));
        return Optional.of(WorkedShift.completed(attributed, in, out, breakMinutes));
    }

    private static long scheduledMinutes(WorkItemResponse item) {
        long length = Duration.between(item.scheduledStartAt(), item.scheduledEndAt()).toMinutes();
        return Math.max(0, length - item.breakMinutes());
    }

    private static ScheduledShift.Attendance attendance(WorkItemResponse item) {
        return switch (item.status()) {
            case ABSENT -> ScheduledShift.Attendance.ABSENT;
            case BEFORE_WORK -> ScheduledShift.Attendance.UPCOMING;
            default -> ScheduledShift.Attendance.ATTENDED;
        };
    }

    private static LocalDateTime minute(LocalDateTime time) {
        return time.truncatedTo(ChronoUnit.MINUTES);
    }
}
