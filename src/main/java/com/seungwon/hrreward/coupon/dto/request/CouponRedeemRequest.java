package com.seungwon.hrreward.coupon.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 직원이 보여 준 코드. 하이픈·공백·대소문자는 무시한다 (ABCDE-23456)
public record CouponRedeemRequest(@NotBlank @Size(max = 20) String code) {
}
