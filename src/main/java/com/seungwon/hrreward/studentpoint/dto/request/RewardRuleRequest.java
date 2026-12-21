package com.seungwon.hrreward.studentpoint.dto.request;

import com.seungwon.hrreward.studentpoint.domain.RulePeriod;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardMetric;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 보상 규칙 만들기. 개근(PERFECT_MONTH)은 threshold·period를 무시하고 달마다 1번
 */
public record RewardRuleRequest(@NotBlank @Size(max = 50) String name, @NotNull StudentRewardMetric metric,
                                @Min(1) @Max(1000) Integer threshold, RulePeriod period,
                                @Min(1) @Max(10000) int points,
                                // 선택. CouponIcon 키 (생략하면 기본 아이콘)
                                @Size(max = 30) String iconKey) {

    public int thresholdOrDefault() {
        return threshold == null ? 1 : threshold;
    }

    public RulePeriod periodOrDefault() {
        return period == null ? RulePeriod.MONTH : period;
    }
}
