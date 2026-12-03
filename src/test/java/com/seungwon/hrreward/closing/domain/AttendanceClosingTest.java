package com.seungwon.hrreward.closing.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AttendanceClosingTest {

    private final Store store = Store.create("매장", null, null, null);
    private final User owner = User.create("o@test.com", "hash", "사장", "01000000000");

    @Test
    void closesWholeCalendarMonth() {
        AttendanceClosing closing = AttendanceClosing.closeMonth(store, YearMonth.of(2030, 2), owner,
                LocalDateTime.of(2030, 3, 1, 0, 0));

        assertThat(closing.getPeriodStart()).isEqualTo(LocalDate.of(2030, 2, 1));
        assertThat(closing.getPeriodEnd()).isEqualTo(LocalDate.of(2030, 2, 28));
        assertThat(closing.getMonth()).isEqualTo(YearMonth.of(2030, 2));
        assertThat(closing.isCancelled()).isFalse();
    }

    @Test
    void currentAndFutureMonthsCannotBeClosed() {
        LocalDateTime lastMoment = LocalDateTime.of(2030, 1, 31, 23, 59, 59);

        assertThatThrownBy(() -> AttendanceClosing.closeMonth(store, YearMonth.of(2030, 1), owner, lastMoment))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CLOSING_PERIOD_NOT_ENDED);
        assertThatThrownBy(() -> AttendanceClosing.closeMonth(store, YearMonth.of(2030, 2), owner, lastMoment))
                .extracting("errorCode").isEqualTo(ErrorCode.CLOSING_PERIOD_NOT_ENDED);
    }

    @Test
    void cancelOnlyOnce() {
        AttendanceClosing closing = AttendanceClosing.closeMonth(store, YearMonth.of(2030, 1), owner,
                LocalDateTime.of(2030, 2, 1, 7, 0));
        LocalDateTime at = LocalDateTime.of(2030, 2, 2, 9, 0);

        closing.cancel(owner, at);

        assertThat(closing.isCancelled()).isTrue();
        assertThat(closing.getCancelledAt()).isEqualTo(at);
        assertThat(closing.getCancelledBy()).isSameAs(owner);
        assertThatThrownBy(() -> closing.cancel(owner, at))
                .extracting("errorCode").isEqualTo(ErrorCode.CLOSING_NOT_FOUND);
    }
}
