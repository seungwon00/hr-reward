package com.seungwon.hrreward.payroll.domain;

/**
 * 상시 근로자 수 구분 (사장님이 매장 설정에서 고른다).
 * 5인 미만은 연장·야간·휴일 가산(근로기준법 제56조)이 적용되지 않는다 (제11조 제2항, 시행령 제7조 별표1).
 * 주휴(제55조 제1항)는 둘 다 적용된다
 */
public enum WorkforceSize {
    UNDER_FIVE, FIVE_OR_MORE
}
