package com.seungwon.hrreward.studentpoint.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 수동 지급(+)·차감(−). 사유 필수 */
public record PointAdjustRequest(@Min(-100_000) @Max(100_000) int amount, @NotBlank @Size(max = 100) String memo) {
}
