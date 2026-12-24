package com.seungwon.hrreward.schedule.controller;

import com.seungwon.hrreward.schedule.dto.request.ScheduleCopyRequest;
import com.seungwon.hrreward.schedule.dto.request.ScheduleCreateRequest;
import com.seungwon.hrreward.schedule.dto.request.ScheduleUpdateRequest;
import com.seungwon.hrreward.schedule.dto.response.ScheduleCopyResponse;
import com.seungwon.hrreward.schedule.dto.response.ScheduleResponse;
import com.seungwon.hrreward.schedule.dto.response.ScheduleYearSummaryResponse;
import com.seungwon.hrreward.schedule.service.ScheduleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/stores/{storeId}/schedules")
@RequiredArgsConstructor
public class ScheduleController {

    private final ScheduleService scheduleService;

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<ScheduleResponse> getSchedules(@PathVariable Long storeId,
                                               @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return scheduleService.getSchedules(storeId, from, to);
    }

    @GetMapping("/year-summary")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public ScheduleYearSummaryResponse getYearSummary(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                      @RequestParam int year,
                                                      @RequestParam(required = false) Long memberId) {
        return scheduleService.getYearSummary(storeId, userId, year, memberId);
    }

    @GetMapping("/year-summary/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public ScheduleYearSummaryResponse getMyYearSummary(@PathVariable Long storeId,
                                                        @AuthenticationPrincipal Long userId, @RequestParam int year) {
        return scheduleService.getMyYearSummary(storeId, userId, year);
    }

    @GetMapping("/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<ScheduleResponse> getMySchedules(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                 @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return scheduleService.getMySchedules(storeId, userId, from, to);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ScheduleResponse create(@PathVariable Long storeId, @Valid @RequestBody ScheduleCreateRequest request) {
        return scheduleService.create(storeId, request);
    }

    @PutMapping("/{scheduleId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ScheduleResponse update(@PathVariable Long storeId, @PathVariable Long scheduleId,
                                   @Valid @RequestBody ScheduleUpdateRequest request) {
        return scheduleService.update(storeId, scheduleId, request);
    }

    @DeleteMapping("/{scheduleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public void delete(@PathVariable Long storeId, @PathVariable Long scheduleId) {
        scheduleService.delete(storeId, scheduleId);
    }

    @PostMapping("/copy-previous-week")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ScheduleCopyResponse copyPreviousWeek(@PathVariable Long storeId,
                                                 @Valid @RequestBody ScheduleCopyRequest request) {
        return scheduleService.copyPreviousWeek(storeId, request.weekStart());
    }
}
