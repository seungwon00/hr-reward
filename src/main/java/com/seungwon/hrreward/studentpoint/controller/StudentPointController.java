package com.seungwon.hrreward.studentpoint.controller;

import com.seungwon.hrreward.coupon.dto.response.CouponResponse;
import com.seungwon.hrreward.studentpoint.dto.request.ExchangeCouponCancelRequest;
import com.seungwon.hrreward.studentpoint.dto.request.ExchangeItemPriceRequest;
import com.seungwon.hrreward.studentpoint.dto.request.ExchangeItemRequest;
import com.seungwon.hrreward.studentpoint.dto.request.PointAdjustRequest;
import com.seungwon.hrreward.studentpoint.dto.request.PointExchangeRequest;
import com.seungwon.hrreward.studentpoint.dto.request.RewardRuleRequest;
import com.seungwon.hrreward.studentpoint.dto.request.RewardRuleUpdateRequest;
import com.seungwon.hrreward.studentpoint.dto.response.ExchangeItemResponse;
import com.seungwon.hrreward.studentpoint.dto.response.RewardRuleResponse;
import com.seungwon.hrreward.studentpoint.dto.response.StudentBalanceResponse;
import com.seungwon.hrreward.studentpoint.dto.response.StudentPointsResponse;
import com.seungwon.hrreward.studentpoint.service.PointCatalogService;
import com.seungwon.hrreward.studentpoint.service.StudentPointService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 학생 포인트 (원장·실장, 학원만): 보상 규칙, 교환 상품, 학생별 포인트·수동 지급/차감·교환·교환 취소
@RestController
@RequestMapping("/api/v1/stores/{storeId}")
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
@RequiredArgsConstructor
public class StudentPointController {

    private final PointCatalogService catalogService;
    private final StudentPointService pointService;

    @GetMapping("/student-reward-rules")
    public List<RewardRuleResponse> getRules(@PathVariable Long storeId) {
        return catalogService.getRules(storeId);
    }

    @PostMapping("/student-reward-rules")
    public ResponseEntity<RewardRuleResponse> createRule(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                         @Valid @RequestBody RewardRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.createRule(storeId, userId, request));
    }

    @PatchMapping("/student-reward-rules/{ruleId}")
    public RewardRuleResponse updateRule(@PathVariable Long storeId, @PathVariable Long ruleId,
                                         @Valid @RequestBody RewardRuleUpdateRequest request) {
        return catalogService.updateRule(storeId, ruleId, request);
    }

    @PostMapping("/student-reward-rules/{ruleId}/activate")
    public RewardRuleResponse activateRule(@PathVariable Long storeId, @PathVariable Long ruleId) {
        return catalogService.setRuleActive(storeId, ruleId, true);
    }

    @PostMapping("/student-reward-rules/{ruleId}/deactivate")
    public RewardRuleResponse deactivateRule(@PathVariable Long storeId, @PathVariable Long ruleId) {
        return catalogService.setRuleActive(storeId, ruleId, false);
    }

    @GetMapping("/point-exchange-items")
    public List<ExchangeItemResponse> getItems(@PathVariable Long storeId) {
        return catalogService.getItems(storeId);
    }

    @PostMapping("/point-exchange-items")
    public ResponseEntity<ExchangeItemResponse> createItem(@PathVariable Long storeId,
                                                           @Valid @RequestBody ExchangeItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogService.createItem(storeId, request));
    }

    @PatchMapping("/point-exchange-items/{itemId}")
    public ExchangeItemResponse changePrice(@PathVariable Long storeId, @PathVariable Long itemId,
                                            @Valid @RequestBody ExchangeItemPriceRequest request) {
        return catalogService.changePrice(storeId, itemId, request.price());
    }

    @PostMapping("/point-exchange-items/{itemId}/activate")
    public ExchangeItemResponse activateItem(@PathVariable Long storeId, @PathVariable Long itemId) {
        return catalogService.setItemActive(storeId, itemId, true);
    }

    @PostMapping("/point-exchange-items/{itemId}/deactivate")
    public ExchangeItemResponse deactivateItem(@PathVariable Long storeId, @PathVariable Long itemId) {
        return catalogService.setItemActive(storeId, itemId, false);
    }

    @GetMapping("/student-points")
    public List<StudentBalanceResponse> getBalances(@PathVariable Long storeId) {
        return pointService.getBalances(storeId);
    }

    @GetMapping("/students/{studentId}/points")
    public StudentPointsResponse getPoints(@PathVariable Long storeId, @PathVariable Long studentId) {
        return pointService.getPoints(storeId, studentId);
    }

    @PostMapping("/students/{studentId}/points/adjust")
    public StudentPointsResponse adjust(@PathVariable Long storeId, @PathVariable Long studentId,
                                        @AuthenticationPrincipal Long userId,
                                        @Valid @RequestBody PointAdjustRequest request) {
        return pointService.adjust(storeId, studentId, userId, request);
    }

    @PostMapping("/students/{studentId}/exchanges")
    public ResponseEntity<CouponResponse> exchange(@PathVariable Long storeId, @PathVariable Long studentId,
                                                   @AuthenticationPrincipal Long userId,
                                                   @Valid @RequestBody PointExchangeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pointService.exchange(storeId, studentId, userId, request.itemId()));
    }

    @PostMapping("/students/{studentId}/coupons/{couponId}/cancel")
    public StudentPointsResponse cancelExchange(@PathVariable Long storeId, @PathVariable Long studentId,
                                                @PathVariable Long couponId, @AuthenticationPrincipal Long userId,
                                                @Valid @RequestBody(required = false) ExchangeCouponCancelRequest request) {
        return pointService.cancelExchange(storeId, studentId, couponId, userId,
                request == null ? null : request.reason());
    }
}
