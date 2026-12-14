package com.seungwon.hrreward.payroll.domain;

import java.math.BigDecimal;

/**
 * 명세서 "계산 방법" 한 줄 (근로기준법 시행령 제27조의2 제5호: 시간 수와 계산 방법).
 * 지급 항목은 minutes·hourlyWage·multiplier, 공제 항목은 base(공제 기준 금액)·rate를 채운다
 */
public record PayrollLine(PayItem item, BigDecimal minutes, BigDecimal hourlyWage, BigDecimal multiplier,
                          BigDecimal base, BigDecimal rate, BigDecimal amount, String note) {

    static PayrollLine pay(PayItem item, BigDecimal minutes, BigDecimal hourlyWage, BigDecimal multiplier,
                           BigDecimal amount, String note) {
        return new PayrollLine(item, minutes, hourlyWage, multiplier, null, null, amount, note);
    }

    static PayrollLine deduction(PayItem item, BigDecimal base, BigDecimal rate, BigDecimal amount, String note) {
        return new PayrollLine(item, null, null, null, base, rate, amount, note);
    }
}
