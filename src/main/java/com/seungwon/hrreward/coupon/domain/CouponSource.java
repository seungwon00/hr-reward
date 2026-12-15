package com.seungwon.hrreward.coupon.domain;

/**
 * 쿠폰 출처. RULE은 보상 규칙(마감된 근태 판정) 결과로 지급한 쿠폰,
 * EXCHANGE는 학원 학생이 포인트로 바꾼 쿠폰 (받는 사람이 학생)
 */
public enum CouponSource {
    MANUAL, RULE, EXCHANGE
}
