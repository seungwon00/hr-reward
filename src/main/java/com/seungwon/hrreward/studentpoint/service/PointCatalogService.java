package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.coupon.domain.CouponIcon;
import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.coupon.service.CouponTemplateService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.studentpoint.domain.PointExchangeItem;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardRule;
import com.seungwon.hrreward.studentpoint.dto.request.ExchangeItemRequest;
import com.seungwon.hrreward.studentpoint.dto.request.RewardRuleRequest;
import com.seungwon.hrreward.studentpoint.dto.request.RewardRuleUpdateRequest;
import com.seungwon.hrreward.studentpoint.dto.response.ExchangeItemResponse;
import com.seungwon.hrreward.studentpoint.dto.response.RewardRuleResponse;
import com.seungwon.hrreward.studentpoint.repository.PointExchangeItemRepository;
import com.seungwon.hrreward.studentpoint.repository.StudentRewardRuleRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 보상 규칙과 교환 상품 관리 (원장·실장, 학원만). 둘 다 삭제하지 않고 끈다.
 * 규칙의 지표·횟수·기간은 바꾸지 않는다 (지난 적립과 맞지 않게 되므로 새 규칙으로)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PointCatalogService {

    private final StudentRewardRuleRepository ruleRepository;
    private final PointExchangeItemRepository itemRepository;
    private final CouponTemplateService templateService;
    private final StoreService storeService;
    private final UserService userService;

    public List<RewardRuleResponse> getRules(Long storeId) {
        storeService.requireAcademy(storeId);
        return ruleRepository.findByStore(storeId).stream().map(RewardRuleResponse::from).toList();
    }

    @Transactional
    public RewardRuleResponse createRule(Long storeId, Long userId, RewardRuleRequest request) {
        Store store = storeService.requireAcademy(storeId);
        CouponIcon icon = CouponIcon.fromKey(request.iconKey());
        StudentRewardRule rule = StudentRewardRule.create(store, request.name(), request.metric(),
                request.thresholdOrDefault(), request.periodOrDefault(), request.points(),
                userService.getReference(userId));
        rule.changeIcon(icon);
        return RewardRuleResponse.from(ruleRepository.save(rule));
    }

    @Transactional
    public RewardRuleResponse updateRule(Long storeId, Long ruleId, RewardRuleUpdateRequest request) {
        storeService.requireAcademy(storeId);
        StudentRewardRule rule = getRule(storeId, ruleId);
        rule.change(request.name(), request.points());
        // 생략하면 아이콘은 그대로 (빈 문자열 = 지우기)
        if (request.iconKey() != null) {
            rule.changeIcon(CouponIcon.fromKey(request.iconKey()));
        }
        return RewardRuleResponse.from(rule);
    }

    @Transactional
    public RewardRuleResponse setRuleActive(Long storeId, Long ruleId, boolean active) {
        storeService.requireAcademy(storeId);
        StudentRewardRule rule = getRule(storeId, ruleId);
        if (active) {
            rule.activate();
        } else {
            rule.deactivate();
        }
        return RewardRuleResponse.from(rule);
    }

    public List<ExchangeItemResponse> getItems(Long storeId) {
        storeService.requireAcademy(storeId);
        return itemRepository.findByStore(storeId).stream().map(ExchangeItemResponse::from).toList();
    }

    @Transactional
    public ExchangeItemResponse createItem(Long storeId, ExchangeItemRequest request) {
        storeService.requireAcademy(storeId);
        CouponTemplate template = templateService.getTemplate(storeId, request.templateId());
        template.requireActive();
        return ExchangeItemResponse.from(itemRepository.save(PointExchangeItem.create(template, request.price())));
    }

    @Transactional
    public ExchangeItemResponse changePrice(Long storeId, Long itemId, int price) {
        storeService.requireAcademy(storeId);
        PointExchangeItem item = getItem(storeId, itemId);
        item.changePrice(price);
        return ExchangeItemResponse.from(item);
    }

    @Transactional
    public ExchangeItemResponse setItemActive(Long storeId, Long itemId, boolean active) {
        storeService.requireAcademy(storeId);
        PointExchangeItem item = getItem(storeId, itemId);
        if (active) {
            item.activate();
        } else {
            item.deactivate();
        }
        return ExchangeItemResponse.from(item);
    }

    private StudentRewardRule getRule(Long storeId, Long ruleId) {
        return ruleRepository.findByIdAndStoreId(ruleId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_REWARD_RULE_NOT_FOUND));
    }

    private PointExchangeItem getItem(Long storeId, Long itemId) {
        return itemRepository.findByIdAndStoreId(itemId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXCHANGE_ITEM_NOT_FOUND));
    }
}
