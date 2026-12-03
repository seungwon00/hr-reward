package com.seungwon.hrreward.coupon.domain;

/** 화면에 보이는 상태: 저장된 상태 + 조회 시점의 만료 판정 */
public enum CouponView {
    /** ISSUED이고 만료 전 */
    AVAILABLE,
    USED,
    /** ISSUED이고 expires_at 이후 */
    EXPIRED,
    CANCELLED
}
