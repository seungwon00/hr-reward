package com.seungwon.hrreward.coupon.dto.request;

import jakarta.validation.constraints.Size;

// 사유는 선택. 비어 있으면 사유 없이 취소
public record CouponCancelRequest(@Size(max = 100) String reason) {
}
