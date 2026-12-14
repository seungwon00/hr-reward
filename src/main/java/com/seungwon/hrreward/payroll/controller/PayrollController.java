package com.seungwon.hrreward.payroll.controller;

import com.seungwon.hrreward.payroll.dto.response.PayrollMonthResponse;
import com.seungwon.hrreward.payroll.dto.response.PayrollRowResponse;
import com.seungwon.hrreward.payroll.service.PayrollService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

// 예상 급여 미리보기: 인건비 표는 OWNER만, 본인 예상 급여는 모든 구성원(매장이 공개를 끄면 403 Y004)
@RestController
@RequestMapping("/api/v1/stores/{storeId}/payroll")
@RequiredArgsConstructor
public class PayrollController {

    private final PayrollService payrollService;

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public PayrollMonthResponse getMonth(@PathVariable Long storeId, @RequestParam YearMonth month) {
        return payrollService.getMonth(storeId, month);
    }

    @GetMapping("/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public PayrollRowResponse getMine(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                      @RequestParam YearMonth month) {
        return payrollService.getMine(storeId, userId, month);
    }
}
