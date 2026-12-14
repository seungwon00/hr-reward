package com.seungwon.hrreward.payroll.domain;

/** 명세서 항목. 연장·야간·휴일은 기본급(100%) 위에 붙는 가산분만이다 */
public enum PayItem {
    BASE, WEEKLY_HOLIDAY, OVERTIME, NIGHT, HOLIDAY, HOLIDAY_OVER8,
    INCOME_TAX, LOCAL_INCOME_TAX, NATIONAL_PENSION, HEALTH_INSURANCE, LONG_TERM_CARE, EMPLOYMENT_INSURANCE;

    public boolean isDeduction() {
        return ordinal() >= INCOME_TAX.ordinal();
    }
}
