package com.seungwon.hrreward.reward.dto.response;

import com.seungwon.hrreward.reward.domain.RewardRule;
import com.seungwon.hrreward.reward.domain.RewardRuleType;

/** couponActive: 쿠폰 종류가 중지됐으면 false (그 규칙은 마감 때 계산되지 않는다) */
public record RewardRuleResponse(Long ruleId, RewardRuleType type, String name, Integer minScheduleCount,
                                 Integer minWorkHours, Integer minCoverCount, Long couponTemplateId, String couponName, int quantity,
                                 boolean active, boolean couponActive) {

    public static RewardRuleResponse from(RewardRule rule) {
        return new RewardRuleResponse(rule.getId(), rule.getType(), rule.getName(), rule.getMinScheduleCount(),
                rule.getMinWorkMinutes() != null ? rule.getMinWorkMinutes() / 60 : null, rule.getMinCoverCount(),
                rule.getCouponTemplate().getId(), rule.getCouponTemplate().getName(), rule.getQuantity(),
                rule.isActive(), rule.getCouponTemplate().isActive());
    }
}
