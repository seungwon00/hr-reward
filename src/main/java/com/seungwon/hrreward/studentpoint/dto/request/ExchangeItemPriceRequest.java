package com.seungwon.hrreward.studentpoint.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record ExchangeItemPriceRequest(@Min(1) @Max(1_000_000) int price) {
}
