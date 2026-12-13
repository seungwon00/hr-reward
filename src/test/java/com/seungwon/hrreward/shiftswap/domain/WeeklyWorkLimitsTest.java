package com.seungwon.hrreward.shiftswap.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class WeeklyWorkLimitsTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "2030-01-14, 2030-01-14", // 월
            "2030-01-15, 2030-01-14",
            "2030-01-20, 2030-01-14", // 일
            "2030-01-21, 2030-01-21",
    })
    void weekStartsOnMonday(LocalDate day, LocalDate weekStart) {
        assertThat(WeeklyWorkLimits.weekStartOf(day)).isEqualTo(weekStart);
    }

    @Test
    void newWeeklyHolidayOnlyWhenCrossing15Hours() {
        assertThat(WeeklyWorkLimits.warnings(14 * 60, 18 * 60)).containsExactly(WeeklyWorkWarning.NEW_WEEKLY_HOLIDAY);
        assertThat(WeeklyWorkLimits.warnings(14 * 60, 15 * 60)).containsExactly(WeeklyWorkWarning.NEW_WEEKLY_HOLIDAY);
        assertThat(WeeklyWorkLimits.warnings(14 * 60, 15 * 60 - 1)).isEmpty();
        // 이미 15시간 이상이면 새로 생기는 게 아니다
        assertThat(WeeklyWorkLimits.warnings(15 * 60, 20 * 60)).isEmpty();
    }

    @Test
    void over52HoursOnlyWhenExceeding() {
        assertThat(WeeklyWorkLimits.warnings(50 * 60, 54 * 60)).containsExactly(WeeklyWorkWarning.OVER_52_HOURS);
        assertThat(WeeklyWorkLimits.warnings(44 * 60, 52 * 60)).isEmpty();
        assertThat(WeeklyWorkLimits.warnings(10 * 60, 53 * 60))
                .containsExactly(WeeklyWorkWarning.NEW_WEEKLY_HOLIDAY, WeeklyWorkWarning.OVER_52_HOURS);
    }
}
