package com.seungwon.hrreward.guardian.controller;

import com.seungwon.hrreward.guardian.dto.response.LinkCodeIssuedResponse;
import com.seungwon.hrreward.guardian.dto.response.StudentGuardiansResponse;
import com.seungwon.hrreward.guardian.service.GuardianLinkService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 원장·실장의 학생 보호자 관리 (MANAGER 이상, 학원만, 설계 6.1). 코드 원문이 담긴 응답은 저장되지 않게 no-store
@RestController
@RequestMapping("/api/v1/stores/{storeId}/students/{studentId}")
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
@RequiredArgsConstructor
public class StudentGuardianController {

    private final GuardianLinkService linkService;

    @PostMapping("/link-codes")
    public ResponseEntity<LinkCodeIssuedResponse> issueCode(@PathVariable Long storeId, @PathVariable Long studentId,
                                                            @AuthenticationPrincipal Long userId) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(linkService.issueCode(storeId, studentId, userId));
    }

    @DeleteMapping("/link-codes/active")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeActiveCode(@PathVariable Long storeId, @PathVariable Long studentId) {
        linkService.revokeActiveCode(storeId, studentId);
    }

    @GetMapping("/guardians")
    public StudentGuardiansResponse getGuardians(@PathVariable Long storeId, @PathVariable Long studentId) {
        return linkService.getGuardians(storeId, studentId);
    }

    @DeleteMapping("/guardians/{linkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeLink(@PathVariable Long storeId, @PathVariable Long studentId, @PathVariable Long linkId,
                           @AuthenticationPrincipal Long userId) {
        linkService.revokeLink(storeId, studentId, linkId, userId);
    }
}
