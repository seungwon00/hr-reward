package com.seungwon.hrreward.coupon.controller;

import com.seungwon.hrreward.coupon.dto.request.CouponTemplateRequest;
import com.seungwon.hrreward.coupon.dto.response.CouponTemplateResponse;
import com.seungwon.hrreward.coupon.service.CouponTemplateService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 쿠폰 종류 관리 (MANAGER 이상)
@RestController
@RequestMapping("/api/v1/stores/{storeId}/coupon-templates")
@RequiredArgsConstructor
public class CouponTemplateController {

    private final CouponTemplateService templateService;

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<CouponTemplateResponse> getTemplates(@PathVariable Long storeId,
                                                     @RequestParam(defaultValue = "false") boolean includeInactive) {
        return templateService.getTemplates(storeId, includeInactive);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponTemplateResponse create(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                         @Valid @RequestBody CouponTemplateRequest request) {
        return templateService.create(storeId, userId, request);
    }

    @PutMapping("/{templateId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponTemplateResponse update(@PathVariable Long storeId, @PathVariable Long templateId,
                                         @Valid @RequestBody CouponTemplateRequest request) {
        return templateService.update(storeId, templateId, request);
    }

    @PostMapping("/{templateId}/deactivate")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponTemplateResponse deactivate(@PathVariable Long storeId, @PathVariable Long templateId) {
        return templateService.deactivate(storeId, templateId);
    }

    @PostMapping("/{templateId}/activate")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CouponTemplateResponse activate(@PathVariable Long storeId, @PathVariable Long templateId) {
        return templateService.activate(storeId, templateId);
    }
}
