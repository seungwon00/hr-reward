package com.seungwon.hrreward.attendance.domain;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 근무 항목의 상태·지각·조퇴·실근무 시간 판정. 조회 시점(now) 기준으로 계산하는 순수 함수라 DB에 결과를 저장하지 않는다.
 * 시각 비교는 분 단위로 자른 값으로 한다 (화면에 "09:05"로 보이는 출근이 지각이 되지 않게).
 */
public final class WorkStatusPolicy {

    static final Duration SCHEDULED_EXPIRY_AFTER_END = Duration.ofHours(6);
    static final Duration UNSCHEDULED_EXPIRY_AFTER_CLOCK_IN = Duration.ofHours(16);

    private WorkStatusPolicy() {
    }

    /** 일정 (없으면 일정 외 근무) */
    public record Shift(LocalDateTime startAt, LocalDateTime endAt, int breakMinutes) {
        long lengthMinutes() {
            return Duration.between(startAt, endAt).toMinutes();
        }
    }

    /** 출퇴근 기록 (없으면 아직 출근 전). grace는 출근 시점에 기록에 저장한 허용 시간 */
    public record Punch(LocalDateTime clockInAt, LocalDateTime clockOutAt, LocalDateTime missedClockOutAt, Grace grace) {
    }

    /** 지각·조퇴 허용 시간(분) */
    public record Grace(int lateMinutes, int earlyLeaveMinutes) {
    }

    /** workMinutes: 퇴근 완료(COMPLETED)일 때만 값이 있다 */
    public record Result(WorkStatus status, boolean late, boolean earlyLeave, boolean unscheduled, Long workMinutes) {
    }

    // 지각·조퇴는 기록에 저장된 허용 시간으로 판정한다. 매장 설정을 나중에 바꿔도 지난 기록의 판정은 그대로다
    public static Result evaluate(Shift shift, Punch punch, LocalDateTime now) {
        boolean unscheduled = shift == null;
        if (punch == null) {
            if (unscheduled) {
                throw new IllegalArgumentException("일정도 출근 기록도 없는 근무 항목은 없다");
            }
            WorkStatus status = now.isBefore(shift.endAt()) ? WorkStatus.BEFORE_WORK : WorkStatus.ABSENT;
            return new Result(status, false, false, false, null);
        }

        Grace grace = punch.grace();
        LocalDateTime clockIn = minute(punch.clockInAt());
        boolean late = !unscheduled && clockIn.isAfter(shift.startAt().plusMinutes(grace.lateMinutes()));

        if (punch.clockOutAt() == null) {
            boolean missing = punch.missedClockOutAt() != null
                    || isClockOutExpired(unscheduled ? null : shift.endAt(), punch.clockInAt(), now);
            return new Result(missing ? WorkStatus.MISSING_CLOCK_OUT : WorkStatus.WORKING, late, false, unscheduled, null);
        }

        LocalDateTime clockOut = minute(punch.clockOutAt());
        boolean earlyLeave = !unscheduled && clockOut.isBefore(shift.endAt().minusMinutes(grace.earlyLeaveMinutes()));
        return new Result(WorkStatus.COMPLETED, late, earlyLeave, unscheduled, workMinutes(shift, clockIn, clockOut));
    }

    // 퇴근 가능 시간이 지났는지: 일정이 있으면 종료 + 6시간, 일정 외 근무면 출근 + 16시간
    public static boolean isClockOutExpired(LocalDateTime scheduledEndAt, LocalDateTime clockInAt, LocalDateTime now) {
        LocalDateTime deadline = scheduledEndAt != null
                ? scheduledEndAt.plus(SCHEDULED_EXPIRY_AFTER_END)
                : clockInAt.plus(UNSCHEDULED_EXPIRY_AFTER_CLOCK_IN);
        return now.isAfter(deadline);
    }

    /**
     * 실근무 시간(분) = 체류시간(퇴근 - 출근) - 차감 휴게.
     * - 일정 있음, 체류시간이 일정 길이 이상: 일정의 휴게시간을 그대로 뺀다
     * - 일정 있음, 체류시간이 일정보다 짧음(지각·조퇴): 일정 휴게와 "체류시간 기준 법정 최소 휴게" 중 작은 값.
     *   예) 09~18시(휴게 1시간) 일정에 12시 조퇴 → 체류 3시간이라 휴게를 쓰지 않았다고 보고 0분 차감
     * - 일정 외 근무: 체류시간 기준 법정 최소 휴게를 뺀다
     */
    static long workMinutes(Shift shift, LocalDateTime clockIn, LocalDateTime clockOut) {
        long stay = Duration.between(clockIn, clockOut).toMinutes();
        long deducted;
        if (shift == null) {
            deducted = LegalBreak.minimumForShiftLength(stay);
        } else if (stay >= shift.lengthMinutes()) {
            deducted = shift.breakMinutes();
        } else {
            deducted = Math.min(shift.breakMinutes(), LegalBreak.minimumForShiftLength(stay));
        }
        return Math.max(0, stay - deducted);
    }

    private static LocalDateTime minute(LocalDateTime time) {
        return time.truncatedTo(ChronoUnit.MINUTES);
    }
}
