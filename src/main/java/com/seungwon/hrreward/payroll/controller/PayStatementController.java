package com.seungwon.hrreward.payroll.controller;

import com.seungwon.hrreward.payroll.dto.response.PayStatementResponse;
import com.seungwon.hrreward.payroll.dto.response.PayStatementSummaryResponse;
import com.seungwon.hrreward.payroll.service.PayStatementService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

// 임금명세서: 목록은 OWNER만, 상세는 OWNER 또는 본인(매니저·퇴사자도 본인 것만), 본인 명세서는 예상 급여 공개 설정과 무관
@RestController
@RequestMapping("/api/v1/stores/{storeId}/payroll/statements")
@RequiredArgsConstructor
public class PayStatementController {

    private final PayStatementService payStatementService;

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public List<PayStatementSummaryResponse> getMonth(@PathVariable Long storeId, @RequestParam YearMonth month) {
        return payStatementService.getMonth(storeId, month);
    }

    @GetMapping("/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public PayStatementResponse getMine(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                        @RequestParam YearMonth month) {
        return payStatementService.getMine(storeId, userId, month);
    }

    // 본인 명세서 목록 (퇴사한 직원도)
    @GetMapping("/mine")
    @PreAuthorize("@storeAuth.isCurrentOrFormerMember(#storeId)")
    public List<PayStatementSummaryResponse> getMyStatements(@PathVariable Long storeId,
                                                             @AuthenticationPrincipal Long userId) {
        return payStatementService.getMyStatements(storeId, userId);
    }

    // 사장님은 전 직원, 그 밖에는 본인 것만 (퇴사한 직원도)
    @GetMapping("/{statementId}")
    @PreAuthorize("@storeAuth.isCurrentOrFormerMember(#storeId)")
    public PayStatementResponse get(@PathVariable Long storeId, @PathVariable Long statementId,
                                    @AuthenticationPrincipal Long userId) {
        return payStatementService.get(storeId, userId, statementId);
    }
}
