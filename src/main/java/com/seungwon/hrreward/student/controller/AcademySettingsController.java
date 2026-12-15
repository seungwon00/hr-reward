package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.dto.request.AcademySettingsRequest;
import com.seungwon.hrreward.student.dto.response.AcademySettingsResponse;
import com.seungwon.hrreward.student.dto.response.ConsentFormResponse;
import com.seungwon.hrreward.student.service.AcademySettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// 학원 설정 (조회 MANAGER 이상, 변경 OWNER)과 인쇄용 동의서 값
@RestController
@RequiredArgsConstructor
public class AcademySettingsController {

    private final AcademySettingsService settingsService;

    @GetMapping("/api/v1/stores/{storeId}/academy-settings")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public AcademySettingsResponse getSettings(@PathVariable Long storeId) {
        return settingsService.getSettings(storeId);
    }

    @PutMapping("/api/v1/stores/{storeId}/academy-settings")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public AcademySettingsResponse change(@PathVariable Long storeId,
                                          @Valid @RequestBody AcademySettingsRequest request) {
        return settingsService.change(storeId, request);
    }

    @GetMapping("/api/v1/stores/{storeId}/academy-consent-form")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ConsentFormResponse getConsentForm(@PathVariable Long storeId) {
        return settingsService.getConsentForm(storeId);
    }
}
