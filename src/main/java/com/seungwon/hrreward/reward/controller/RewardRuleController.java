package com.seungwon.hrreward.reward.controller;

import com.seungwon.hrreward.reward.dto.request.RewardRuleRequest;
import com.seungwon.hrreward.reward.dto.response.RewardRuleResponse;
import com.seungwon.hrreward.reward.service.RewardRuleService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 보상 규칙: 조회는 MANAGER 이상, 만들기·수정·켜기/끄기는 OWNER (승인 권한과 같다)
@RestController
@RequestMapping("/api/v1/stores/{storeId}/reward-rules")
@RequiredArgsConstructor
public class RewardRuleController {

    private final RewardRuleService ruleService;

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<RewardRuleResponse> getRules(@PathVariable Long storeId) {
        return ruleService.getRules(storeId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public RewardRuleResponse create(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                     @Valid @RequestBody RewardRuleRequest request) {
        return ruleService.create(storeId, userId, request);
    }

    @PutMapping("/{ruleId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public RewardRuleResponse update(@PathVariable Long storeId, @PathVariable Long ruleId,
                                     @Valid @RequestBody RewardRuleRequest request) {
        return ruleService.update(storeId, ruleId, request);
    }

    @PostMapping("/{ruleId}/activate")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public RewardRuleResponse activate(@PathVariable Long storeId, @PathVariable Long ruleId) {
        return ruleService.activate(storeId, ruleId);
    }

    @PostMapping("/{ruleId}/deactivate")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public RewardRuleResponse deactivate(@PathVariable Long storeId, @PathVariable Long ruleId) {
        return ruleService.deactivate(storeId, ruleId);
    }
}
