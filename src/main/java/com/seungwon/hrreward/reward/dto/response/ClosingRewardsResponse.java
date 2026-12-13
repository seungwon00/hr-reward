package com.seungwon.hrreward.reward.dto.response;

import com.seungwon.hrreward.closing.domain.AttendanceClosingSummary;
import com.seungwon.hrreward.closing.service.ClosingRewardChecker;
import com.seungwon.hrreward.reward.domain.RewardCandidate;
import com.seungwon.hrreward.reward.domain.RewardCandidateStatus;
import com.seungwon.hrreward.reward.domain.RewardRuleType;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * 마감된 달의 보상 검토 화면. groups: 규칙별 후보 (계산 시점 스냅샷 기준, 무효 후보 제외).
 * skippedRules: 켜져 있지만 쿠폰 종류가 중지돼 이 마감에서 계산되지 않은 규칙 (경고 표시용)
 */
public record ClosingRewardsResponse(Long closingId, YearMonth yearMonth, ClosingRewardChecker.RewardCounts counts,
                                     List<RuleGroup> groups, List<SkippedRule> skippedRules) {

    public record RuleGroup(Long ruleId, RewardRuleType ruleType, String ruleName, Integer minScheduleCount,
                            Integer minWorkHours, Integer minCoverCount, String couponName, int quantity, List<Candidate> candidates) {

        public static RuleGroup of(RewardCandidate first, List<Candidate> candidates) {
            return new RuleGroup(first.getRule().getId(), first.getRuleType(), first.getRuleName(),
                    first.getMinScheduleCount(), first.getMinWorkMinutes() != null ? first.getMinWorkMinutes() / 60 : null,
                    first.getMinCoverCount(),
                    first.getCouponName(), first.getQuantity(), candidates);
        }
    }

    /** 판정 근거는 마감 스냅샷 값. decidedByName이 null이고 excludeReason이 있으면 시스템 제외(퇴사) */
    public record Candidate(Long candidateId, Long memberId, String memberName, RewardCandidateStatus status,
                            int scheduleCount, int workDayCount, int workMinutes, int swapCoveredCount,
                            String excludeReason,
                            String decidedByName, LocalDateTime decidedAt) {

        public static Candidate from(RewardCandidate c) {
            AttendanceClosingSummary s = c.getSummary();
            return new Candidate(c.getId(), c.getMember().getId(), c.getMember().getUser().getName(), c.getStatus(),
                    s.getScheduleCount(), s.getWorkDayCount(), s.getWorkMinutes(), s.getSwapCoveredCount(),
                    c.getExcludeReason(),
                    c.getDecidedBy() != null ? c.getDecidedBy().getName() : null, c.getDecidedAt());
        }
    }

    public record SkippedRule(Long ruleId, String ruleName, String couponName) {
    }
}
