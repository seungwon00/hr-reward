package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.dto.request.CorrectionRejectRequest;
import com.seungwon.hrreward.attendance.dto.request.RecordAddRequest;
import com.seungwon.hrreward.attendance.dto.request.RecordCorrectionRequest;
import com.seungwon.hrreward.attendance.dto.response.CorrectionDecisionResponse;
import com.seungwon.hrreward.attendance.dto.response.CorrectionRequestResponse;
import com.seungwon.hrreward.attendance.dto.response.CorrectionResultResponse;
import com.seungwon.hrreward.attendance.dto.response.PendingCorrectionsResponse;
import com.seungwon.hrreward.attendance.dto.response.RecordHistoryResponse;
import com.seungwon.hrreward.attendance.dto.response.RecordRevertResponse;
import com.seungwon.hrreward.attendance.service.AttendanceCorrectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 출퇴근 기록 수정·추가·되돌리기와 승인 요청.
 * 수정·추가는 직원도 부를 수 있고, 본인 기록인지·역할·매장 모드에 따라 바로 반영 또는 승인 요청이 된다 (서비스가 결정)
 */
@RestController
@RequestMapping("/api/v1/stores/{storeId}/attendances")
@RequiredArgsConstructor
public class AttendanceCorrectionController {

    private final AttendanceCorrectionService correctionService;

    @PatchMapping("/records/{attendanceId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public CorrectionResultResponse correct(@PathVariable Long storeId, @PathVariable Long attendanceId,
                                            @AuthenticationPrincipal Long userId,
                                            @Valid @RequestBody RecordCorrectionRequest request) {
        return correctionService.correct(storeId, userId, attendanceId, request.toDraft());
    }

    @PostMapping("/records")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public CorrectionResultResponse add(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                        @Valid @RequestBody RecordAddRequest request) {
        return correctionService.add(storeId, userId, request.memberId(), request.scheduleId(), request.toDraft());
    }

    @GetMapping("/records/{attendanceId}/history")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public RecordHistoryResponse getHistory(@PathVariable Long storeId, @PathVariable Long attendanceId,
                                            @AuthenticationPrincipal Long userId) {
        return correctionService.getHistory(storeId, userId, attendanceId);
    }

    @PostMapping("/records/{attendanceId}/revert")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public RecordRevertResponse revert(@PathVariable Long storeId, @PathVariable Long attendanceId,
                                       @AuthenticationPrincipal Long userId) {
        return correctionService.revert(storeId, userId, attendanceId);
    }

    @GetMapping("/me/correction-requests")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<CorrectionRequestResponse> getMine(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                   @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return correctionService.getMine(storeId, userId, from, to);
    }

    @PostMapping("/me/correction-requests/{requestId}/cancel")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public CorrectionDecisionResponse cancel(@PathVariable Long storeId, @PathVariable Long requestId,
                                             @AuthenticationPrincipal Long userId) {
        return correctionService.cancel(storeId, userId, requestId);
    }

    @GetMapping("/correction-requests")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public PendingCorrectionsResponse getPending(@PathVariable Long storeId) {
        return correctionService.getPending(storeId);
    }

    @PostMapping("/correction-requests/{requestId}/approve")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CorrectionDecisionResponse approve(@PathVariable Long storeId, @PathVariable Long requestId,
                                              @AuthenticationPrincipal Long userId) {
        return correctionService.approve(storeId, userId, requestId);
    }

    @PostMapping("/correction-requests/{requestId}/reject")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public CorrectionDecisionResponse reject(@PathVariable Long storeId, @PathVariable Long requestId,
                                             @AuthenticationPrincipal Long userId,
                                             @Valid @RequestBody(required = false) CorrectionRejectRequest request) {
        return correctionService.reject(storeId, userId, requestId, request != null ? request.note() : null);
    }
}
