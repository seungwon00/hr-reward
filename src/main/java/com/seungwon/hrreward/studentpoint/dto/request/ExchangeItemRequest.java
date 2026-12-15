package com.seungwon.hrreward.studentpoint.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 교환 상품: 쿠폰 종류 + 필요 포인트 */
public record ExchangeItemRequest(@NotNull Long templateId, @Min(1) @Max(1_000_000) int price) {
}
