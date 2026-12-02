package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.service.AttendanceService;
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

@RestController
@RequestMapping("/api/v1/stores/{storeId}/attendances")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    @PostMapping("/clock-in")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public WorkItemResponse clockIn(@PathVariable Long storeId, @AuthenticationPrincipal Long userId) {
        return attendanceService.clockIn(storeId, userId);
    }

    @PostMapping("/clock-out")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public WorkItemResponse clockOut(@PathVariable Long storeId, @AuthenticationPrincipal Long userId) {
        return attendanceService.clockOut(storeId, userId);
    }

    @GetMapping("/me/today")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<WorkItemResponse> getMyToday(@PathVariable Long storeId, @AuthenticationPrincipal Long userId) {
        return attendanceService.getMyToday(storeId, userId);
    }

    @GetMapping("/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<WorkItemResponse> getMine(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                          @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return attendanceService.getMine(storeId, userId, from, to);
    }

    @GetMapping("/today")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<WorkItemResponse> getToday(@PathVariable Long storeId) {
        return attendanceService.getToday(storeId);
    }

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<WorkItemResponse> getRecords(@PathVariable Long storeId,
                                             @RequestParam(required = false) Long memberId,
                                             @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return attendanceService.getRecords(storeId, memberId, from, to);
    }
}
