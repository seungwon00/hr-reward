package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.studentpoint.domain.RulePeriod;

/**
 * 규칙 하나의 진행: 이번 기간 횟수와 다음 적립까지 남은 횟수
 */
public record RuleProgress(Long ruleId, String name, String iconKey, int threshold, RulePeriod period, int points, int count,
                           int remaining) {
}
