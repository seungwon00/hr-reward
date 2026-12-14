package com.seungwon.hrreward.payroll.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StorePaySettingsTest {

    @Test
    @DisplayName("기본: 다음 달 10일 지급")
    void defaultsToNextMonthTenth() {
        assertThat(StorePaySettings.defaults(1L).payDateOf(YearMonth.of(2026, 12))).isEqualTo(LocalDate.of(2027, 1, 10));
    }

    @Test
    @DisplayName("지급일이 그 달에 없으면 말일 (1월분 다음 달 31일 → 2/28), 그 달 지급")
    void clipsToMonthEnd() {
        StorePaySettings settings = StorePaySettings.defaults(1L);
        settings.change(WorkforceSize.UNDER_FIVE, true, 31, 1);
        assertThat(settings.payDateOf(YearMonth.of(2027, 1))).isEqualTo(LocalDate.of(2027, 2, 28));

        settings.change(WorkforceSize.UNDER_FIVE, true, 25, 0);
        assertThat(settings.payDateOf(YearMonth.of(2026, 12))).isEqualTo(LocalDate.of(2026, 12, 25));
    }

    @Test
    void rejectsOutOfRange() {
        StorePaySettings settings = StorePaySettings.defaults(1L);
        assertThatThrownBy(() -> settings.change(WorkforceSize.UNDER_FIVE, true, 0, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> settings.change(WorkforceSize.UNDER_FIVE, true, 10, 2))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
