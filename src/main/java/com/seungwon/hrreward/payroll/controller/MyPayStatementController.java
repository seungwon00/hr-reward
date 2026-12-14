package com.seungwon.hrreward.payroll.controller;

import com.seungwon.hrreward.payroll.dto.response.FormerStoreResponse;
import com.seungwon.hrreward.payroll.service.PayStatementService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 로그인 사용자 본인: 퇴사한 매장 중 확정 명세서가 있는 곳 (매장 선택 화면의 "명세서 보기")
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MyPayStatementController {

    private final PayStatementService payStatementService;

    @GetMapping("/former-stores")
    public List<FormerStoreResponse> getFormerStores(@AuthenticationPrincipal Long userId) {
        return payStatementService.getFormerStores(userId);
    }
}
