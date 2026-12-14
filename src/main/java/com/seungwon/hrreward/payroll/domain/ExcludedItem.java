package com.seungwon.hrreward.payroll.domain;

/**
 * 법상 생길 수 있지만 이 계산에 반영하지 않은 항목 (명세서·미리보기에 "반영 안 된 항목"으로 표시).
 * 둘 다 5인 이상 사업장에만 해당한다
 */
public enum ExcludedItem {
    /** 쉬는 관공서 공휴일의 유급휴일 임금 (근로기준법 제55조 제2항) */
    PUBLIC_HOLIDAY_PAID_LEAVE,
    /** 단시간근로자의 소정근로시간 초과 근로 가산 (기간제 및 단시간근로자 보호 등에 관한 법률 제6조 제3항) */
    PART_TIME_OVERTIME_PREMIUM
}
