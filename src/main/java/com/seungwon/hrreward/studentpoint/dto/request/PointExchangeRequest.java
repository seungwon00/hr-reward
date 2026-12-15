package com.seungwon.hrreward.studentpoint.dto.request;

import jakarta.validation.constraints.NotNull;

public record PointExchangeRequest(@NotNull Long itemId) {
}
