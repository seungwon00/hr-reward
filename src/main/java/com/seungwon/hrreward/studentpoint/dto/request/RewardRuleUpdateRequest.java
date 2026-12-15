package com.seungwon.hrreward.studentpoint.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 이름·점수만 바꾼다 (바꾼 점수는 앞으로의 적립에만) */
public record RewardRuleUpdateRequest(@NotBlank @Size(max = 50) String name, @Min(1) @Max(10000) int points) {
}
