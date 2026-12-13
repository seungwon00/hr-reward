package com.seungwon.hrreward.reward.service;

import com.seungwon.hrreward.attendance.domain.WorkStatus;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.service.AttendanceService;
import com.seungwon.hrreward.closing.domain.AttendanceClosedEvent;
import com.seungwon.hrreward.closing.domain.AttendanceClosing;
import com.seungwon.hrreward.closing.domain.AttendanceClosingCancelledEvent;
import com.seungwon.hrreward.closing.domain.AttendanceClosingSummary;
import com.seungwon.hrreward.closing.domain.AttendanceTally;
import com.seungwon.hrreward.closing.service.AttendanceClosingService;
import com.seungwon.hrreward.closing.service.ClosingRewardChecker;
import com.seungwon.hrreward.coupon.service.CouponService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.reward.domain.RewardCandidate;
import com.seungwon.hrreward.reward.domain.RewardCandidateStatus;
import com.seungwon.hrreward.reward.domain.RewardCondition;
import com.seungwon.hrreward.reward.domain.RewardRule;
import com.seungwon.hrreward.reward.domain.RewardRuleType;
import com.seungwon.hrreward.reward.dto.response.ClosingRewardsResponse;
import com.seungwon.hrreward.reward.dto.response.RewardProgressResponse;
import com.seungwon.hrreward.reward.repository.RewardCandidateRepository;
import com.seungwon.hrreward.reward.repository.RewardRuleRepository;
import com.seungwon.hrreward.shiftswap.service.ShiftSwapService;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 보상 후보 계산·검토·승인과 직원 진행 상황.
 * 판정 입력은 마감 스냅샷(attendance_closing_summaries)뿐이고, 진행 상황만 마감 전 실시간 집계를 쓴다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RewardService {

    static final String MEMBER_LEFT_REASON = "퇴사";

    private final RewardRuleRepository ruleRepository;
    private final RewardCandidateRepository candidateRepository;
    private final AttendanceClosingService closingService;
    private final AttendanceService attendanceService;
    private final CouponService couponService;
    private final ShiftSwapService shiftSwapService;
    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final UserService userService;
    private final Clock clock;

    /**
     * 마감 직후 같은 트랜잭션에서 켜진 규칙 × 마감 스냅샷으로 후보를 만든다 (실패하면 마감도 롤백).
     * 제외: 스냅샷이 LEFT인 직원, 사장님, 쿠폰 종류가 중지된 규칙(검토 화면에 경고)
     */
    @EventListener
    @Transactional
    public void calculateOnClosed(AttendanceClosedEvent event) {
        AttendanceClosing closing = closingService.getActiveClosing(event.storeId(), event.month());
        List<AttendanceClosingSummary> summaries = closingService.getSummaries(event.closingId()).stream()
                .filter(s -> s.getMemberStatus() == StoreMemberStatus.ACTIVE)
                .filter(s -> s.getMember().getRole() != StoreRole.OWNER)
                .toList();
        List<RewardCandidate> candidates = new ArrayList<>();
        for (RewardRule rule : ruleRepository.findActiveByStore(event.storeId())) {
            if (!rule.getCouponTemplate().isActive()) {
                continue;
            }
            RewardCondition condition = rule.condition();
            summaries.stream()
                    .filter(s -> condition.isMetBy(s.toTally()))
                    .forEach(s -> candidates.add(RewardCandidate.of(closing, rule, s)));
        }
        candidateRepository.saveAll(candidates);
    }

    /** 마감 취소: 지급 전(대기·제외) 후보를 무효 처리한다. 지급된 후보가 있으면 마감 취소 자체가 막힌다 */
    @EventListener
    @Transactional
    public void voidOnClosingCancelled(AttendanceClosingCancelledEvent event) {
        candidateRepository.findByClosingAndStatuses(event.closingId(),
                        List.of(RewardCandidateStatus.PENDING, RewardCandidateStatus.EXCLUDED))
                .forEach(RewardCandidate::voidByClosingCancel);
    }

    public ClosingRewardsResponse getRewards(Long storeId, YearMonth month) {
        AttendanceClosing closing = closingService.getActiveClosing(storeId, month);
        List<RewardCandidate> candidates = candidateRepository.findValidByClosing(closing.getId());

        Map<Long, List<RewardCandidate>> byRule = candidates.stream()
                .collect(Collectors.groupingBy(c -> c.getRule().getId(), LinkedHashMap::new, Collectors.toList()));
        List<ClosingRewardsResponse.RuleGroup> groups = byRule.values().stream()
                .map(list -> ClosingRewardsResponse.RuleGroup.of(list.getFirst(),
                        list.stream().map(ClosingRewardsResponse.Candidate::from).toList()))
                .toList();

        // 켜져 있지만 쿠폰 종류가 중지돼 이 마감에서 계산되지 않은 규칙 (대상이 없었던 규칙과 구분하려고 후보 유무도 본다)
        Set<Long> calculatedRules = byRule.keySet();
        List<ClosingRewardsResponse.SkippedRule> skipped = ruleRepository.findActiveByStore(storeId).stream()
                .filter(r -> !r.getCouponTemplate().isActive() && !calculatedRules.contains(r.getId()))
                .map(r -> new ClosingRewardsResponse.SkippedRule(r.getId(), r.getName(), r.getCouponTemplate().getName()))
                .toList();

        return new ClosingRewardsResponse(closing.getId(), month, counts(candidates), groups, skipped);
    }

    /**
     * 대기 중인 후보를 모두 승인하고 쿠폰을 지급한다 (source = RULE, 사유 "11월 개근 보상").
     * 매장 행 배타 락으로 마감 취소·다른 승인과 직렬화한다 — 같은 요청이 두 번 와도 두 번째는 대기 후보가 없어 아무것도 하지 않는다.
     * 승인 시점에 ACTIVE가 아닌 직원(마감 후 퇴사)은 지급하지 않고 자동 제외한다
     */
    @Transactional
    public ClosingRewardsResponse approve(Long storeId, Long userId, YearMonth month) {
        storeService.lockForUpdate(storeId);
        AttendanceClosing closing = closingService.getActiveClosing(storeId, month);
        List<RewardCandidate> pending = candidateRepository.findByClosingAndStatuses(closing.getId(),
                List.of(RewardCandidateStatus.PENDING));
        if (pending.isEmpty()) {
            return getRewards(storeId, month);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        Set<Long> memberIds = new HashSet<>(pending.stream().map(c -> c.getMember().getId()).toList());
        Map<Long, StoreMember> members = storeMemberService.lockMembers(storeId, memberIds).stream()
                .collect(Collectors.toMap(StoreMember::getId, Function.identity()));
        for (RewardCandidate candidate : pending) {
            StoreMember member = members.get(candidate.getMember().getId());
            if (member == null || member.getStatus() != StoreMemberStatus.ACTIVE) {
                candidate.excludeBySystem(MEMBER_LEFT_REASON, now);
                continue;
            }
            couponService.issueForReward(candidate.getCouponTemplate(), member, candidate.getQuantity(),
                    couponReason(month, candidate.getRuleName()), userId, candidate.couponSnapshot(),
                    candidate.couponSource());
            candidate.approve(userService.getReference(userId), now);
        }
        return getRewards(storeId, month);
    }

    @Transactional
    public ClosingRewardsResponse exclude(Long storeId, Long userId, Long candidateId) {
        storeService.lockForUpdate(storeId);
        RewardCandidate candidate = getCandidate(storeId, candidateId);
        candidate.exclude(userService.getReference(userId), LocalDateTime.now(clock));
        return getRewards(storeId, candidate.getClosing().getMonth());
    }

    @Transactional
    public ClosingRewardsResponse include(Long storeId, Long candidateId) {
        storeService.lockForUpdate(storeId);
        RewardCandidate candidate = getCandidate(storeId, candidateId);
        candidate.include();
        return getRewards(storeId, candidate.getClosing().getMonth());
    }

    /**
     * 이번 달 보상 진행 상황 (본인). 마감 전이라 지금 기준 실시간 집계이고, 실제 지급은 마감 스냅샷으로 판단한다.
     * 사장님은 보상 대상이 아니라 빈 목록
     */
    public List<RewardProgressResponse> getMyProgress(Long storeId, Long userId) {
        StoreMember member = storeMemberService.getActiveMemberOfUser(storeId, userId);
        if (member.getRole() == StoreRole.OWNER) {
            return List.of();
        }
        List<RewardRule> rules = ruleRepository.findActiveByStore(storeId).stream()
                .filter(r -> r.getCouponTemplate().isActive())
                .toList();
        if (rules.isEmpty()) {
            return List.of();
        }
        YearMonth month = YearMonth.now(clock);
        List<WorkItemResponse> items = attendanceService.getRecords(storeId, member.getId(), month.atDay(1),
                month.atEndOfMonth());
        // 마감 스냅샷과 같은 계산 (대타 완료 횟수 포함). 이 직원의 항목만 넣으므로 결과도 이 직원 것만 쓴다
        AttendanceTally tally = AttendanceClosingService.tally(items,
                        shiftSwapService.findTaken(AttendanceClosingService.scheduleIds(items)))
                .getOrDefault(member.getId(), AttendanceTally.of(List.of()));
        int remainingSchedules = (int) items.stream()
                .filter(i -> i.scheduleId() != null && i.status() == WorkStatus.BEFORE_WORK)
                .count();
        return rules.stream().map(rule -> progress(rule, tally, remainingSchedules, items)).toList();
    }

    private static RewardProgressResponse progress(RewardRule rule, AttendanceTally tally, int remainingSchedules,
                                                   List<WorkItemResponse> items) {
        String couponName = rule.getCouponTemplate().getName();
        if (rule.getType() == RewardRuleType.PERFECT_ATTENDANCE) {
            Failure failure = firstFailure(items);
            RewardProgressResponse.Status status = failure != null ? RewardProgressResponse.Status.MISSED
                    : tally.scheduleCount() < rule.getMinScheduleCount() ? RewardProgressResponse.Status.NOT_ELIGIBLE
                    : RewardProgressResponse.Status.ON_TRACK;
            return new RewardProgressResponse(rule.getId(), rule.getType(), rule.getName(), couponName,
                    rule.getQuantity(), status, rule.getMinScheduleCount(), tally.scheduleCount(), remainingSchedules,
                    failure != null ? failure.date() : null, failure != null ? failure.kind() : null,
                    null, null, null, null, null, null);
        }
        if (rule.getType() == RewardRuleType.SHIFT_COVER) {
            int remaining = Math.max(0, rule.getMinCoverCount() - tally.swapCoveredCount());
            return new RewardProgressResponse(rule.getId(), rule.getType(), rule.getName(), couponName,
                    rule.getQuantity(), achieved(remaining), null, null, null, null, null, null, null, null,
                    rule.getMinCoverCount(), tally.swapCoveredCount(), remaining);
        }
        int remaining = Math.max(0, rule.getMinWorkMinutes() - tally.workMinutes());
        return new RewardProgressResponse(rule.getId(), rule.getType(), rule.getName(), couponName,
                rule.getQuantity(), achieved(remaining),
                null, null, null, null, null, rule.getMinWorkMinutes(), tally.workMinutes(), remaining,
                null, null, null);
    }

    private static RewardProgressResponse.Status achieved(int remaining) {
        return remaining == 0 ? RewardProgressResponse.Status.ACHIEVED : RewardProgressResponse.Status.ON_TRACK;
    }

    private record Failure(LocalDate date, RewardProgressResponse.FailureKind kind) {
    }

    // 개근을 깬 가장 이른 기록. 한 근무에 여러 개면 결근 > 미퇴근 > 지각 > 조퇴 순으로 하나만
    private static Failure firstFailure(List<WorkItemResponse> items) {
        return items.stream()
                .map(i -> {
                    RewardProgressResponse.FailureKind kind = i.status() == WorkStatus.ABSENT ? RewardProgressResponse.FailureKind.ABSENT
                            : i.status() == WorkStatus.MISSING_CLOCK_OUT ? RewardProgressResponse.FailureKind.MISSING_CLOCK_OUT
                            : i.late() ? RewardProgressResponse.FailureKind.LATE
                            : i.earlyLeave() ? RewardProgressResponse.FailureKind.EARLY_LEAVE
                            : null;
                    return kind == null ? null : new Failure(AttendanceClosingService.toTallyItem(i).day(), kind);
                })
                .filter(Objects::nonNull)
                .min(Comparator.comparing(Failure::date))
                .orElse(null);
    }

    // "11월 개근 보상"
    static String couponReason(YearMonth month, String ruleName) {
        return month.getMonthValue() + "월 " + ruleName;
    }

    private static ClosingRewardChecker.RewardCounts counts(
            List<RewardCandidate> candidates) {
        Map<RewardCandidateStatus, Long> byStatus = candidates.stream()
                .collect(Collectors.groupingBy(RewardCandidate::getStatus, Collectors.counting()));
        return new ClosingRewardChecker.RewardCounts(
                byStatus.getOrDefault(RewardCandidateStatus.PENDING, 0L).intValue(),
                byStatus.getOrDefault(RewardCandidateStatus.APPROVED, 0L).intValue(),
                byStatus.getOrDefault(RewardCandidateStatus.EXCLUDED, 0L).intValue());
    }

    // 다른 매장의 candidateId면 404
    private RewardCandidate getCandidate(Long storeId, Long candidateId) {
        return candidateRepository.findByIdAndStoreId(candidateId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REWARD_CANDIDATE_NOT_FOUND));
    }
}
