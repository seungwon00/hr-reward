package com.seungwon.hrreward.studentattendance.controller;

import com.seungwon.hrreward.studentattendance.dto.request.SessionMarkRequest;
import com.seungwon.hrreward.studentattendance.dto.request.StudentVisitCorrectionRequest;
import com.seungwon.hrreward.studentattendance.dto.request.StudentVisitRequest;
import com.seungwon.hrreward.studentattendance.dto.response.SessionMarkResponse;
import com.seungwon.hrreward.studentattendance.dto.response.StudentAttendanceResponse;
import com.seungwon.hrreward.studentattendance.dto.response.StudentVisitResponse;
import com.seungwon.hrreward.studentattendance.dto.response.TodayBoardResponse;
import com.seungwon.hrreward.studentattendance.dto.response.StudentClosingResponse;
import com.seungwon.hrreward.studentattendance.service.SessionMarkService;
import com.seungwon.hrreward.studentattendance.service.StudentClosingService;
import com.seungwon.hrreward.studentattendance.service.StudentAttendanceQueryService;
import com.seungwon.hrreward.studentattendance.service.StudentVisitService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

// 학생 출석 (학원만). 조회는 강사도(담당 반만), 방문 추가·수정·무효와 사유 결석·출석 인정은 실장 이상
@RestController
@RequestMapping("/api/v1/stores/{storeId}")
@RequiredArgsConstructor
public class StudentAttendanceController {

    private final StudentAttendanceQueryService queryService;
    private final StudentVisitService visitService;
    private final SessionMarkService markService;
    private final StudentClosingService closingService;

    @GetMapping("/student-attendance/today")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public TodayBoardResponse getBoard(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                       @RequestParam(required = false)
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return queryService.getBoard(storeId, userId, date);
    }

    @GetMapping("/students/{studentId}/attendance")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public StudentAttendanceResponse getMonth(@PathVariable Long storeId, @PathVariable Long studentId,
                                              @AuthenticationPrincipal Long userId,
                                              @RequestParam YearMonth month) {
        return queryService.getMonth(storeId, userId, studentId, month);
    }

    @PostMapping("/student-visits")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ResponseEntity<StudentVisitResponse> addVisit(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                         @Valid @RequestBody StudentVisitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(visitService.addManually(storeId, userId, request));
    }

    @PatchMapping("/student-visits/{visitId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public StudentVisitResponse correctVisit(@PathVariable Long storeId, @PathVariable Long visitId,
                                             @AuthenticationPrincipal Long userId,
                                             @Valid @RequestBody StudentVisitCorrectionRequest request) {
        return visitService.correct(storeId, visitId, userId, request);
    }

    @PostMapping("/student-visits/{visitId}/void")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public StudentVisitResponse voidVisit(@PathVariable Long storeId, @PathVariable Long visitId,
                                          @AuthenticationPrincipal Long userId) {
        return visitService.voidVisit(storeId, visitId, userId);
    }

    @PutMapping("/student-session-marks")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public SessionMarkResponse mark(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                    @Valid @RequestBody SessionMarkRequest request) {
        return markService.mark(storeId, userId, request);
    }

    @GetMapping("/student-closings")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<StudentClosingResponse> getClosings(@PathVariable Long storeId) {
        return closingService.getClosings(storeId);
    }

    @GetMapping("/student-closings/{yearMonth}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public StudentClosingResponse getClosing(@PathVariable Long storeId, @PathVariable YearMonth yearMonth) {
        return closingService.getClosing(storeId, yearMonth);
    }

    @PostMapping("/student-closings/{yearMonth}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ResponseEntity<StudentClosingResponse> close(@PathVariable Long storeId, @PathVariable YearMonth yearMonth,
                                                        @AuthenticationPrincipal Long userId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(closingService.close(storeId, userId, yearMonth));
    }

    // 마감 취소: 그달 출석을 다시 고칠 수 있고, 마감으로 적립한 개근 포인트는 되돌린다
    @DeleteMapping("/student-closings/{yearMonth}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public StudentClosingResponse cancelClosing(@PathVariable Long storeId, @PathVariable YearMonth yearMonth,
                                                @AuthenticationPrincipal Long userId) {
        return closingService.cancel(storeId, userId, yearMonth);
    }

    @DeleteMapping("/student-session-marks/{markId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ResponseEntity<Void> unmark(@PathVariable Long storeId, @PathVariable Long markId) {
        markService.unmark(storeId, markId);
        return ResponseEntity.noContent().build();
    }
}
