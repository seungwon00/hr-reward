package com.seungwon.hrreward.shiftswap.controller;

import com.seungwon.hrreward.shiftswap.dto.response.OpenSwapResponse;
import com.seungwon.hrreward.shiftswap.dto.response.SwapResponse;
import com.seungwon.hrreward.shiftswap.dto.response.TakePreviewResponse;
import com.seungwon.hrreward.shiftswap.service.ShiftSwapService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// 대타 구하기. 올리기·받기·취소는 모든 구성원(EMPLOYEE 이상), 되돌리기·매장 내역은 MANAGER 이상
@RestController
@RequestMapping("/api/v1/stores/{storeId}")
@RequiredArgsConstructor
public class ShiftSwapController {

    private final ShiftSwapService shiftSwapService;

    @PostMapping("/schedules/{scheduleId}/swap-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public SwapResponse open(@PathVariable Long storeId, @PathVariable Long scheduleId,
                             @AuthenticationPrincipal Long userId) {
        return shiftSwapService.open(storeId, scheduleId, userId);
    }

    @GetMapping("/swap-requests/open")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<OpenSwapResponse> getOpen(@PathVariable Long storeId, @AuthenticationPrincipal Long userId) {
        return shiftSwapService.getOpen(storeId, userId);
    }

    @GetMapping("/swap-requests/{swapId}/take-preview")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public TakePreviewResponse previewTake(@PathVariable Long storeId, @PathVariable Long swapId,
                                           @AuthenticationPrincipal Long userId) {
        return shiftSwapService.previewTake(storeId, swapId, userId);
    }

    @PostMapping("/swap-requests/{swapId}/take")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public SwapResponse take(@PathVariable Long storeId, @PathVariable Long swapId,
                             @AuthenticationPrincipal Long userId) {
        return shiftSwapService.take(storeId, swapId, userId);
    }

    @PostMapping("/swap-requests/{swapId}/cancel")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public SwapResponse cancel(@PathVariable Long storeId, @PathVariable Long swapId,
                               @AuthenticationPrincipal Long userId) {
        return shiftSwapService.cancel(storeId, swapId, userId);
    }

    @PostMapping("/swap-requests/{swapId}/revert")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public SwapResponse revert(@PathVariable Long storeId, @PathVariable Long swapId,
                               @AuthenticationPrincipal Long userId) {
        return shiftSwapService.revert(storeId, swapId, userId);
    }

    @GetMapping("/swap-requests/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<SwapResponse> getMine(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                      @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return shiftSwapService.getMine(storeId, userId, from, to);
    }

    @GetMapping("/swap-requests")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<SwapResponse> getStoreHistory(@PathVariable Long storeId,
                                              @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return shiftSwapService.getStoreHistory(storeId, from, to);
    }
}
