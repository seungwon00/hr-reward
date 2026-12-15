package com.seungwon.hrreward.studentpoint.dto.request;

import jakarta.validation.constraints.Size;

/** 교환 쿠폰 취소 (포인트 환불). 사유는 선택 */
public record ExchangeCouponCancelRequest(@Size(max = 100) String reason) {
}
