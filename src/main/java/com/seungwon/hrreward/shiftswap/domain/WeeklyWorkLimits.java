package com.seungwon.hrreward.shiftswap.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * 대타를 받기 전 주간 근무 시간 경고. 주는 월~일, 근무는 시작한 날의 주에 속한다 (웹 weekWorkMinutes와 같은 규칙).
 * 주휴: 주 소정근로 15시간 이상(근로기준법 제18조 제3항의 반대 해석), 상한: 주 52시간(제53조 연장 포함)
 */
public final class WeeklyWorkLimits {

    static final long WEEKLY_HOLIDAY_MINUTES = 15 * 60;
    static final long MAX_WEEKLY_MINUTES = 52 * 60;

    private WeeklyWorkLimits() {
    }

    public static LocalDate weekStartOf(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static List<WeeklyWorkWarning> warnings(long minutesBefore, long minutesAfter) {
        List<WeeklyWorkWarning> warnings = new ArrayList<>();
        if (minutesBefore < WEEKLY_HOLIDAY_MINUTES && minutesAfter >= WEEKLY_HOLIDAY_MINUTES) {
            warnings.add(WeeklyWorkWarning.NEW_WEEKLY_HOLIDAY);
        }
        if (minutesAfter > MAX_WEEKLY_MINUTES) {
            warnings.add(WeeklyWorkWarning.OVER_52_HOURS);
        }
        return warnings;
    }
}
