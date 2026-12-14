package com.seungwon.hrreward.payroll.controller;

import com.seungwon.hrreward.payroll.dto.request.HourlyWageCreateRequest;
import com.seungwon.hrreward.payroll.dto.request.HourlyWageUpdateRequest;
import com.seungwon.hrreward.payroll.dto.request.PayProfileRequest;
import com.seungwon.hrreward.payroll.dto.request.PaySettingsRequest;
import com.seungwon.hrreward.payroll.dto.response.HourlyWageResponse;
import com.seungwon.hrreward.payroll.dto.response.PayProfileResponse;
import com.seungwon.hrreward.payroll.dto.response.PaySettingsResponse;
import com.seungwon.hrreward.payroll.service.HourlyWageService;
import com.seungwon.hrreward.payroll.service.PaySettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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

// 급여 설정: 매장 급여 설정·시급 이력·직원 급여 설정. 급여는 민감 정보라 모두 OWNER만 (MANAGER 불가)
@RestController
@RequestMapping("/api/v1/stores/{storeId}")
@RequiredArgsConstructor
public class PaySettingsController {

    private final PaySettingsService paySettingsService;
    private final HourlyWageService hourlyWageService;

    @GetMapping("/pay-settings")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public PaySettingsResponse getSettings(@PathVariable Long storeId) {
        return paySettingsService.getSettings(storeId);
    }

    @PutMapping("/pay-settings")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public PaySettingsResponse changeSettings(@PathVariable Long storeId, @Valid @RequestBody PaySettingsRequest request) {
        return paySettingsService.changeSettings(storeId, request);
    }

    // memberId 없으면 매장 기본 시급 이력
    @GetMapping("/hourly-wages")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public List<HourlyWageResponse> getWages(@PathVariable Long storeId, @RequestParam(required = false) Long memberId) {
        return hourlyWageService.getHistory(storeId, memberId);
    }

    @PostMapping("/hourly-wages")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public HourlyWageResponse createWage(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                         @Valid @RequestBody HourlyWageCreateRequest request) {
        return hourlyWageService.create(storeId, userId, request);
    }

    @PutMapping("/hourly-wages/{wageId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public HourlyWageResponse changeWage(@PathVariable Long storeId, @PathVariable Long wageId,
                                         @Valid @RequestBody HourlyWageUpdateRequest request) {
        return hourlyWageService.changeWage(storeId, wageId, request);
    }

    @DeleteMapping("/hourly-wages/{wageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public void deleteWage(@PathVariable Long storeId, @PathVariable Long wageId) {
        hourlyWageService.delete(storeId, wageId);
    }

    @GetMapping("/members/{memberId}/pay-profile")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public PayProfileResponse getProfile(@PathVariable Long storeId, @PathVariable Long memberId) {
        return paySettingsService.getProfile(storeId, memberId);
    }

    @PutMapping("/members/{memberId}/pay-profile")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public PayProfileResponse changeProfile(@PathVariable Long storeId, @PathVariable Long memberId,
                                            @Valid @RequestBody PayProfileRequest request) {
        return paySettingsService.changeProfile(storeId, memberId, request);
    }
}
