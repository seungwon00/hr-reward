package com.seungwon.hrreward.payroll.domain;

/** 직원별 공제 방식: 없음 / 3.3%(사업소득 원천징수) / 4대보험 근로자 부담 근사치 */
public enum DeductionType {
    NONE, BUSINESS_INCOME, SOCIAL_INSURANCE
}
