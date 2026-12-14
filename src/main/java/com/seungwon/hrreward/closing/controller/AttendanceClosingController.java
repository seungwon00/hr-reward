package com.seungwon.hrreward.closing.controller;

import com.seungwon.hrreward.closing.dto.request.ClosingCreateRequest;
import com.seungwon.hrreward.closing.dto.response.ClosedPeriodResponse;
import com.seungwon.hrreward.closing.dto.response.ClosingMonthResponse;
import com.seungwon.hrreward.closing.service.AttendanceClosingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1/stores/{storeId}/attendance-closings")
@RequiredArgsConstructor
public class AttendanceClosingController {

    private final AttendanceClosingService closingService;

    // 근무표·직원 달력의 자물쇠 표시용이라 직원도 조회할 수 있다
    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<ClosedPeriodResponse> getClosedPeriods(@PathVariable Long storeId, @RequestParam int year) {
        return closingService.getClosedPeriods(storeId, year);
    }

    @GetMapping("/{yearMonth}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClosingMonthResponse getMonth(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                         @PathVariable YearMonth yearMonth) {
        return closingService.getMonth(storeId, userId, yearMonth);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public ClosingMonthResponse close(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                      @Valid @RequestBody ClosingCreateRequest request) {
        return closingService.close(storeId, userId, request.yearMonth());
    }

    @PostMapping("/{yearMonth}/cancel")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public ClosingMonthResponse cancel(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                       @PathVariable YearMonth yearMonth) {
        return closingService.cancel(storeId, userId, yearMonth);
    }
}
