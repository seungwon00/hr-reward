package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.dto.response.AcademyYearSummaryResponse;
import com.seungwon.hrreward.student.service.AcademyYearSummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 학원 연간 달력 요약. 강사는 본인 수업만 (서비스에서 확인)
@RestController
@RequestMapping("/api/v1/stores/{storeId}/academy")
@RequiredArgsConstructor
public class AcademyYearSummaryController {

    private final AcademyYearSummaryService yearSummaryService;

    @GetMapping("/year-summary")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public AcademyYearSummaryResponse getYearSummary(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                     @RequestParam int year,
                                                     @RequestParam(required = false) Long teacherId) {
        return yearSummaryService.getYearSummary(storeId, userId, year, teacherId);
    }

    @GetMapping("/year-summary/me")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public AcademyYearSummaryResponse getMyYearSummary(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                       @RequestParam int year) {
        return yearSummaryService.getMyYearSummary(storeId, userId, year);
    }
}
