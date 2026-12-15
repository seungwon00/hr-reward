package com.seungwon.hrreward.studentpoint.domain;

import java.time.LocalDate;
import java.time.YearMonth;

/** 보상 규칙의 횟수를 세는 기간: 달마다 처음부터(MONTH) 또는 누적(ALL) */
public enum RulePeriod {
    MONTH,
    ALL;

    public static final String ALL_KEY = "ALL";

    /** 그 날짜가 속한 기간의 키: "2027-03" 또는 "ALL" */
    public String keyOf(LocalDate date) {
        return this == MONTH ? YearMonth.from(date).toString() : ALL_KEY;
    }
}
