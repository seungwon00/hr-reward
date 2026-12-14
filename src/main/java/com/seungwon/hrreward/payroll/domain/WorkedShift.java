package com.seungwon.hrreward.payroll.domain;

import com.seungwon.hrreward.attendance.domain.LegalBreak;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 실제로 일한 근무 1건 (분 단위로 자른 반영 출근·퇴근).
 * - attributedDate: 근무 귀속일 (일정 시작일, 일정 외 근무는 출근일). 어느 달 급여인지, 1일 8시간의 "하루"를 정한다
 * - breakMinutes: 차감한 휴게. 실근무 = 길이 - 휴게가 WorkStatusPolicy.workMinutes와 같도록 넘긴다
 * - estimated: 퇴근 누락을 일정 종료까지 일한 것으로 추정한 근무
 * 휴게를 언제 쉬었는지는 기록이 없어서 근무 구간의 정가운데에 있다고 본다 (설계 3.0, 결정 3)
 */
public record WorkedShift(LocalDate attributedDate, LocalDateTime start, LocalDateTime end, long breakMinutes,
                          boolean estimated) {

    public WorkedShift {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("근무 종료는 시작보다 늦어야 한다");
        }
        if (breakMinutes < 0 || breakMinutes > lengthMinutes(start, end)) {
            throw new IllegalArgumentException("휴게는 0 이상, 근무 길이 이하여야 한다");
        }
    }

    public static WorkedShift completed(LocalDate attributedDate, LocalDateTime start, LocalDateTime end,
                                        long breakMinutes) {
        return new WorkedShift(attributedDate, start, end, breakMinutes, false);
    }

    /**
     * 퇴근 누락 추정: 일정 종료 시각까지 일한 것으로 본다. 출근이 종료 이후면 일한 시간이 없다.
     * 휴게는 WorkStatusPolicy와 같은 규칙: 일정 길이만큼 있었으면 일정 휴게, 짧으면 일정 휴게와 법정 최소 휴게 중 작은 값
     */
    public static Optional<WorkedShift> estimateMissingClockOut(LocalDate attributedDate, LocalDateTime clockIn,
                                                                LocalDateTime scheduledStart,
                                                                LocalDateTime scheduledEnd, long scheduleBreak) {
        if (!scheduledEnd.isAfter(clockIn)) {
            return Optional.empty();
        }
        long stay = lengthMinutes(clockIn, scheduledEnd);
        long breakMinutes = stay >= lengthMinutes(scheduledStart, scheduledEnd)
                ? scheduleBreak
                : Math.min(scheduleBreak, LegalBreak.minimumForShiftLength(stay));
        return Optional.of(new WorkedShift(attributedDate, clockIn, scheduledEnd, Math.min(breakMinutes, stay), true));
    }

    public long workMinutes() {
        return lengthMinutes(start, end) - breakMinutes;
    }

    /** 일한 1분마다 그 분의 시작 시각 (휴게는 가운데에서 뺀다) */
    List<LocalDateTime> workedMinuteStarts() {
        long length = lengthMinutes(start, end);
        LocalDateTime breakStart = start.plusMinutes((length - breakMinutes) / 2);
        LocalDateTime breakEnd = breakStart.plusMinutes(breakMinutes);
        List<LocalDateTime> minutes = new ArrayList<>((int) workMinutes());
        for (LocalDateTime t = start; t.isBefore(end); t = t.plusMinutes(1)) {
            if (t.isBefore(breakStart) || !t.isBefore(breakEnd)) {
                minutes.add(t);
            }
        }
        return minutes;
    }

    private static long lengthMinutes(LocalDateTime from, LocalDateTime to) {
        return Duration.between(from, to).toMinutes();
    }
}
