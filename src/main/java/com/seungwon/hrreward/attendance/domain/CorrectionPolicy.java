package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 고치거나 추가할 출퇴근 시각의 검증. 출퇴근 버튼과 같은 범위를 쓴다.
 * - 퇴근은 출근보다 늦어야 하고, 둘 다 지난 시각이어야 한다
 * - 일정 있음: 출근은 시작 60분 전 ~ 종료 전(출근 버튼의 일정 연결 구간), 퇴근은 종료 + 6시간까지
 * - 일정 외 근무: 퇴근은 출근 + 16시간까지
 * 같은 직원의 다른 기록과 겹치는지는 저장소를 봐야 해서 서비스가 확인한다.
 */
public final class CorrectionPolicy {

    // 출근 버튼의 일정 연결 구간(ScheduleService.CLOCK_IN_EARLY_WINDOW)과 같은 값
    static final Duration CLOCK_IN_EARLY_WINDOW = Duration.ofMinutes(60);

    private CorrectionPolicy() {
    }

    /** scheduleStartAt·scheduleEndAt이 null이면 일정 외 근무 */
    public static void validate(LocalDateTime scheduleStartAt, LocalDateTime scheduleEndAt,
                                LocalDateTime clockInAt, LocalDateTime clockOutAt, LocalDateTime now) {
        if (!clockOutAt.isAfter(clockInAt)) {
            throw new BusinessException(ErrorCode.CORRECTION_INVALID_RANGE);
        }
        if (clockOutAt.isAfter(now)) {
            throw new BusinessException(ErrorCode.CORRECTION_FUTURE_TIME);
        }
        if (scheduleStartAt == null) {
            if (clockOutAt.isAfter(clockInAt.plus(WorkStatusPolicy.UNSCHEDULED_EXPIRY_AFTER_CLOCK_IN))) {
                throw new BusinessException(ErrorCode.CORRECTION_TOO_LONG);
            }
            return;
        }
        if (clockInAt.isBefore(scheduleStartAt.minus(CLOCK_IN_EARLY_WINDOW))
                || !clockInAt.isBefore(scheduleEndAt)
                || clockOutAt.isAfter(scheduleEndAt.plus(WorkStatusPolicy.SCHEDULED_EXPIRY_AFTER_END))) {
            throw new BusinessException(ErrorCode.CORRECTION_TOO_LONG);
        }
    }
}
