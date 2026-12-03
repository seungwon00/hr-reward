package com.seungwon.hrreward.closing.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.YearMonth;

// yearMonth: "2026-11"
public record ClosingCreateRequest(@NotNull YearMonth yearMonth) {
}
