package com.seungwon.hrreward.reward.service;

import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.coupon.service.CouponTemplateService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.reward.domain.RewardCondition;
import com.seungwon.hrreward.reward.domain.RewardRule;
import com.seungwon.hrreward.reward.dto.request.RewardRuleRequest;
import com.seungwon.hrreward.reward.dto.response.RewardRuleResponse;
import com.seungwon.hrreward.reward.repository.RewardRuleRepository;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// 보상 규칙 관리. 바꾼 내용은 다음 마감부터 반영된다 (이미 계산된 후보는 스냅샷)
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RewardRuleService {

    private final RewardRuleRepository ruleRepository;
    private final CouponTemplateService templateService;
    private final StoreService storeService;
    private final UserService userService;

    public List<RewardRuleResponse> getRules(Long storeId) {
        return ruleRepository.findByStore(storeId).stream().map(RewardRuleResponse::from).toList();
    }

    @Transactional
    public RewardRuleResponse create(Long storeId, Long userId, RewardRuleRequest request) {
        RewardRule rule = RewardRule.create(storeService.getReference(storeId), userService.getReference(userId),
                request.name(), condition(request), template(storeId, request), request.quantity());
        return RewardRuleResponse.from(ruleRepository.save(rule));
    }

    @Transactional
    public RewardRuleResponse update(Long storeId, Long ruleId, RewardRuleRequest request) {
        RewardRule rule = getRule(storeId, ruleId);
        rule.change(request.name(), condition(request), template(storeId, request), request.quantity());
        return RewardRuleResponse.from(rule);
    }

    @Transactional
    public RewardRuleResponse activate(Long storeId, Long ruleId) {
        RewardRule rule = getRule(storeId, ruleId);
        rule.activate();
        return RewardRuleResponse.from(rule);
    }

    @Transactional
    public RewardRuleResponse deactivate(Long storeId, Long ruleId) {
        RewardRule rule = getRule(storeId, ruleId);
        rule.deactivate();
        return RewardRuleResponse.from(rule);
    }

    // 다른 매장의 ruleId면 404
    private RewardRule getRule(Long storeId, Long ruleId) {
        return ruleRepository.findByIdAndStoreId(ruleId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.REWARD_RULE_NOT_FOUND));
    }

    private CouponTemplate template(Long storeId, RewardRuleRequest request) {
        return templateService.getTemplate(storeId, request.couponTemplateId());
    }

    // 유형에 맞는 조건만 쓴다. 누적 근무는 시간 단위로 받아 분으로 저장
    private static RewardCondition condition(RewardRuleRequest request) {
        return switch (request.type()) {
            case PERFECT_ATTENDANCE -> new RewardCondition(request.type(), request.minScheduleCount(), null, null);
            case WORK_HOURS -> new RewardCondition(request.type(), null,
                    request.minWorkHours() != null ? request.minWorkHours() * 60 : null, null);
            case SHIFT_COVER -> new RewardCondition(request.type(), null, null, request.minCoverCount());
        };
    }
}
