package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.dto.request.InvitationIssueRequest;
import com.seungwon.hrreward.store.dto.response.InvitationResponse;
import com.seungwon.hrreward.store.service.StoreInvitationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stores/{storeId}/invitation")
@RequiredArgsConstructor
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
public class StoreInvitationController {

    private final StoreInvitationService invitationService;

    @GetMapping
    public InvitationResponse get(@PathVariable Long storeId) {
        return invitationService.getActive(storeId);
    }

    // 발급 겸 재발급 (기존 활성 코드는 폐기)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse issue(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                    @Valid @RequestBody InvitationIssueRequest request) {
        return invitationService.issue(storeId, userId, request);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable Long storeId) {
        invitationService.revoke(storeId);
    }
}
