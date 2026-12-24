package com.seungwon.hrreward.guardian.dto.response;

import com.seungwon.hrreward.coupon.domain.CouponView;
import com.seungwon.hrreward.coupon.dto.response.CouponResponse;

import java.time.LocalDate;
import java.time.LocalDateTime;

// 보호자가 보는 자녀 쿠폰 (자녀가 받은 것만, 코드 포함 — 설계 7.4). 처리한 직원 이름은 넣지 않는다
public record ChildCouponResponse(Long couponId, String name, String description, String iconKey, String code,
                                  CouponView status, LocalDateTime issuedAt, LocalDateTime expiresAt,
                                  LocalDate lastValidDate, Integer daysLeft, LocalDateTime usedAt) {

    public static ChildCouponResponse from(CouponResponse c) {
        return new ChildCouponResponse(c.couponId(), c.name(), c.description(), c.iconKey(), c.code(), c.status(),
                c.issuedAt(), c.expiresAt(), c.lastValidDate(), c.daysLeft(), c.usedAt());
    }
}
