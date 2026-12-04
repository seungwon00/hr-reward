package com.seungwon.hrreward.reward.controller;

import com.seungwon.hrreward.reward.dto.response.ClosingRewardsResponse;
import com.seungwon.hrreward.reward.dto.response.RewardProgressResponse;
import com.seungwon.hrreward.reward.service.RewardService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1/stores/{storeId}")
@RequiredArgsConstructor
public class RewardController {

    private final RewardService rewardService;

    // 마감된 달의 보상 검토 (규칙별 대상자)
    @GetMapping("/attendance-closings/{yearMonth}/rewards")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClosingRewardsResponse getRewards(@PathVariable Long storeId, @PathVariable YearMonth yearMonth) {
        return rewardService.getRewards(storeId, yearMonth);
    }

    // 대기 중인 대상 전체 승인 → 쿠폰 지급. 같은 요청이 두 번 와도 한 번만 지급된다
    @PostMapping("/attendance-closings/{yearMonth}/rewards/approve")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public ClosingRewardsResponse approve(@PathVariable Long storeId, @PathVariable YearMonth yearMonth,
                                          @AuthenticationPrincipal Long userId) {
        return rewardService.approve(storeId, userId, yearMonth);
    }

    @PostMapping("/reward-candidates/{candidateId}/exclude")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public ClosingRewardsResponse exclude(@PathVariable Long storeId, @PathVariable Long candidateId,
                                          @AuthenticationPrincipal Long userId) {
        return rewardService.exclude(storeId, userId, candidateId);
    }

    @PostMapping("/reward-candidates/{candidateId}/include")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public ClosingRewardsResponse include(@PathVariable Long storeId, @PathVariable Long candidateId) {
        return rewardService.include(storeId, candidateId);
    }

    // 이번 달 보상 진행 상황 (본인, 실시간)
    @GetMapping("/rewards/me/progress")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<RewardProgressResponse> getMyProgress(@PathVariable Long storeId, @AuthenticationPrincipal Long userId) {
        return rewardService.getMyProgress(storeId, userId);
    }
}
