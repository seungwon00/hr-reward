package com.seungwon.hrreward.coupon.controller;

import com.seungwon.hrreward.coupon.domain.CouponRecipient;
import com.seungwon.hrreward.coupon.domain.CouponView;
import com.seungwon.hrreward.coupon.dto.request.CouponCancelRequest;
import com.seungwon.hrreward.coupon.dto.request.CouponIssueRequest;
import com.seungwon.hrreward.coupon.dto.request.CouponRedeemRequest;
import com.seungwon.hrreward.coupon.dto.response.CouponPageResponse;
import com.seungwon.hrreward.coupon.dto.response.CouponResponse;
import com.seungwon.hrreward.coupon.service.CouponService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/stores/{storeId}/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<CouponResponse> issue(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                      @Valid @RequestBody CouponIssueRequest request) {
        return couponService.issue(storeId, userId, request);
    }

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponPageResponse search(@PathVariable Long storeId,
                                     @RequestParam(required = false) CouponView status,
                                     @RequestParam(required = false) Long memberId,
                                     @RequestParam(required = false) Long studentId,
                                     // 선택: STUDENT(학생 교환 쿠폰만) / MEMBER(직원·강사 쿠폰만). 없으면 전체
                                     @RequestParam(required = false) CouponRecipient recipient,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return couponService.search(storeId, status, memberId, studentId, recipient, page, size);
    }

    @PostMapping("/redeem")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponResponse redeem(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                 @Valid @RequestBody CouponRedeemRequest request) {
        return couponService.redeem(storeId, userId, request.code());
    }

    @PostMapping("/{couponId}/use")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponResponse use(@PathVariable Long storeId, @PathVariable Long couponId,
                              @AuthenticationPrincipal Long userId) {
        return couponService.use(storeId, userId, couponId);
    }

    @PostMapping("/{couponId}/cancel")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponResponse cancel(@PathVariable Long storeId, @PathVariable Long couponId,
                                 @AuthenticationPrincipal Long userId,
                                 @Valid @RequestBody(required = false) CouponCancelRequest request) {
        return couponService.cancel(storeId, userId, couponId, request != null ? request.reason() : null);
    }

    // 내 쿠폰함 탭: AVAILABLE(기본) / USED / EXPIRED (만료 + 지급 취소)
    @GetMapping("/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<CouponResponse> getMine(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                        @RequestParam(defaultValue = "AVAILABLE") CouponView status) {
        return couponService.getMine(storeId, userId, status);
    }

    @GetMapping("/me/{couponId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public CouponResponse getMineById(@PathVariable Long storeId, @PathVariable Long couponId,
                                      @AuthenticationPrincipal Long userId) {
        return couponService.getMine(storeId, userId, couponId);
    }
}
