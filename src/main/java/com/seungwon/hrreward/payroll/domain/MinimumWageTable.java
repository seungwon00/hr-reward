package com.seungwon.hrreward.payroll.domain;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/** 연도별 시간급 최저임금 (최저임금법 제6조, 매년 1월 1일 효력). 2026 10,320원, 2027 10,700원 */
public record MinimumWageTable(Map<Integer, BigDecimal> hourlyByYear) {

    public Optional<BigDecimal> of(int year) {
        return Optional.ofNullable(hourlyByYear.get(year));
    }
}
