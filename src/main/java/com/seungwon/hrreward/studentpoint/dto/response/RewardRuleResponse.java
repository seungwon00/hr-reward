package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.coupon.domain.CouponIcon;
import com.seungwon.hrreward.studentpoint.domain.RulePeriod;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardMetric;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardRule;

public record RewardRuleResponse(Long ruleId, String name, String iconKey, StudentRewardMetric metric, int threshold,
                                 RulePeriod period, int points, boolean active) {

    public static RewardRuleResponse from(StudentRewardRule r) {
        return new RewardRuleResponse(r.getId(), r.getName(), CouponIcon.keyOf(r.getIcon()), r.getMetric(), r.getThreshold(), r.getPeriod(),
                r.getPoints(), r.isActive());
    }
}
