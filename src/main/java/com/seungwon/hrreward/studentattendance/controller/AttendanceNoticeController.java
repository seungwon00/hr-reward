package com.seungwon.hrreward.studentattendance.controller;

import com.seungwon.hrreward.studentattendance.dto.response.AttendanceNoticeResponse;
import com.seungwon.hrreward.studentattendance.service.AttendanceNoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// 보호자 출석 연락 — 학원 쪽 (설계 6.3). 보기는 강사까지(담당 수업 학생만), 확인·반려는 원장·실장
@RestController
@RequestMapping("/api/v1/stores/{storeId}")
@RequiredArgsConstructor
public class AttendanceNoticeController {

    private final AttendanceNoticeService noticeService;

    @GetMapping("/attendance-notices")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<AttendanceNoticeResponse> getOfDate(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                                    LocalDate date) {
        return noticeService.getOfDate(storeId, userId, date);
    }

    @GetMapping("/students/{studentId}/attendance-notices")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<AttendanceNoticeResponse> getOfStudent(@PathVariable Long storeId, @PathVariable Long studentId,
                                                       @AuthenticationPrincipal Long userId) {
        return noticeService.getOfStudent(storeId, userId, studentId);
    }

    @PostMapping("/attendance-notices/{noticeId}/confirm")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public AttendanceNoticeResponse confirm(@PathVariable Long storeId, @PathVariable Long noticeId,
                                            @AuthenticationPrincipal Long userId) {
        return noticeService.confirm(storeId, userId, noticeId);
    }

    @PostMapping("/attendance-notices/{noticeId}/reject")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public AttendanceNoticeResponse reject(@PathVariable Long storeId, @PathVariable Long noticeId,
                                           @AuthenticationPrincipal Long userId) {
        return noticeService.reject(storeId, userId, noticeId);
    }
}
