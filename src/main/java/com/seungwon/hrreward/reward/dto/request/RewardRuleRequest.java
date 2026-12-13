package com.seungwon.hrreward.reward.dto.request;

import com.seungwon.hrreward.reward.domain.RewardCondition;
import com.seungwon.hrreward.reward.domain.RewardRuleType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 보상 규칙 만들기·수정. 유형에 맞는 조건 하나만 보낸다:
 * 개근(PERFECT_ATTENDANCE)은 minScheduleCount, 누적 근무(WORK_HOURS)는 minWorkHours, 대타 N회(SHIFT_COVER)는 minCoverCount
 */
public record RewardRuleRequest(
        @NotNull
        RewardRuleType type,
        @NotBlank @Size(max = 30)
        String name,
        @Min(1) @Max(RewardCondition.MAX_SCHEDULE_COUNT)
        Integer minScheduleCount,
        @Min(1) @Max(744)
        Integer minWorkHours,
        @Min(1) @Max(RewardCondition.MAX_COVER_COUNT)
        Integer minCoverCount,
        @NotNull
        Long couponTemplateId,
        @NotNull @Min(1) @Max(10)
        Integer quantity
) {
}
