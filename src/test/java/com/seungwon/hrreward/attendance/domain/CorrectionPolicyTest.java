package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorrectionPolicyTest {

    private static final LocalDateTime START = LocalDateTime.of(2030, 1, 7, 9, 0);
    private static final LocalDateTime END = START.plusHours(9);
    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 10, 12, 0);

    @Test
    void clockOutMustBeAfterClockIn() {
        assertError(() -> scheduled(START, START), ErrorCode.CORRECTION_INVALID_RANGE);
        assertError(() -> scheduled(START, START.minusMinutes(1)), ErrorCode.CORRECTION_INVALID_RANGE);
    }

    @Test
    void futureTimeIsRejected() {
        assertError(() -> CorrectionPolicy.validate(null, null, NOW.minusHours(1), NOW.plusMinutes(1), NOW),
                ErrorCode.CORRECTION_FUTURE_TIME);
        assertThatCode(() -> CorrectionPolicy.validate(null, null, NOW.minusHours(1), NOW, NOW))
                .doesNotThrowAnyException();
    }

    @Test
    void scheduledClockInMustBeInClockInWindow() {
        // 출근 버튼과 같은 구간: 시작 60분 전 ~ 종료 전
        assertThatCode(() -> scheduled(START.minusMinutes(60), END)).doesNotThrowAnyException();
        assertError(() -> scheduled(START.minusMinutes(61), END), ErrorCode.CORRECTION_TOO_LONG);
        assertError(() -> scheduled(END, END.plusHours(1)), ErrorCode.CORRECTION_TOO_LONG);
    }

    @Test
    void scheduledClockOutUntilSixHoursAfterEnd() {
        assertThatCode(() -> scheduled(START, END.plusHours(6))).doesNotThrowAnyException();
        assertError(() -> scheduled(START, END.plusHours(6).plusMinutes(1)), ErrorCode.CORRECTION_TOO_LONG);
    }

    @Test
    void unscheduledUntilSixteenHours() {
        assertThatCode(() -> CorrectionPolicy.validate(null, null, START, START.plusHours(16), NOW))
                .doesNotThrowAnyException();
        assertError(() -> CorrectionPolicy.validate(null, null, START, START.plusHours(16).plusMinutes(1), NOW),
                ErrorCode.CORRECTION_TOO_LONG);
    }

    @Test
    void overnightWorkIsAllowedWithinLimits() {
        // 밤샘: 22시 ~ 다음 날 06시 일정
        LocalDateTime nightStart = START.withHour(22);
        assertThatCode(() -> CorrectionPolicy.validate(nightStart, nightStart.plusHours(8), nightStart,
                nightStart.plusHours(8), NOW)).doesNotThrowAnyException();
    }

    private static void scheduled(LocalDateTime clockIn, LocalDateTime clockOut) {
        CorrectionPolicy.validate(START, END, clockIn, clockOut, NOW);
    }

    private static void assertError(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call).isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(code);
    }
}
