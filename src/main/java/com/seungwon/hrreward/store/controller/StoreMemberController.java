package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.dto.request.MemberRoleChangeRequest;
import com.seungwon.hrreward.store.dto.response.StoreMemberResponse;
import com.seungwon.hrreward.store.service.StoreMemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/stores/{storeId}/members")
@RequiredArgsConstructor
public class StoreMemberController {

    private final StoreMemberService memberService;

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<StoreMemberResponse> getMembers(@PathVariable Long storeId,
                                                @RequestParam(required = false) StoreMemberStatus status) {
        return memberService.getMembers(storeId, status);
    }

    @PostMapping("/{memberId}/approve")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public StoreMemberResponse approve(@PathVariable Long storeId, @PathVariable Long memberId) {
        return memberService.approve(storeId, memberId);
    }

    @PostMapping("/{memberId}/reject")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public StoreMemberResponse reject(@PathVariable Long storeId, @PathVariable Long memberId) {
        return memberService.reject(storeId, memberId);
    }

    @PostMapping("/{memberId}/resign")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public StoreMemberResponse resign(@PathVariable Long storeId, @PathVariable Long memberId,
                                      @AuthenticationPrincipal Long userId) {
        return memberService.resign(storeId, memberId, userId);
    }

    @PatchMapping("/{memberId}/role")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public StoreMemberResponse changeRole(@PathVariable Long storeId, @PathVariable Long memberId,
                                          @Valid @RequestBody MemberRoleChangeRequest request) {
        return memberService.changeRole(storeId, memberId, request.role());
    }
}
