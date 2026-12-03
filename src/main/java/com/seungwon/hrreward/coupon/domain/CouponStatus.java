package com.seungwon.hrreward.coupon.domain;

/** DB에 저장하는 상태. 만료는 저장하지 않고 ISSUED + expires_at으로 판정한다 ({@link CouponView}) */
public enum CouponStatus {
    ISSUED, USED, CANCELLED
}
