package com.seungwon.hrreward.coupon.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CouponCancelRequest(@NotBlank @Size(max = 100) String reason) {
}
