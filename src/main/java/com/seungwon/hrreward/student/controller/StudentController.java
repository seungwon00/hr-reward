package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.domain.StudentStatus;
import com.seungwon.hrreward.student.dto.request.ConsentWithdrawRequest;
import com.seungwon.hrreward.student.dto.request.PaperConsentRequest;
import com.seungwon.hrreward.student.dto.request.StudentRegisterRequest;
import com.seungwon.hrreward.student.dto.request.StudentUpdateRequest;
import com.seungwon.hrreward.student.dto.response.PurgePendingResponse;
import com.seungwon.hrreward.student.dto.response.StudentDetailResponse;
import com.seungwon.hrreward.student.dto.response.StudentPinResponse;
import com.seungwon.hrreward.student.dto.response.StudentResponse;
import com.seungwon.hrreward.student.service.StudentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 학원 학생 관리 (MANAGER 이상, 학원만). PIN 원문이 담긴 응답은 저장되지 않게 no-store
@RestController
@RequestMapping("/api/v1/stores/{storeId}/students")
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
@RequiredArgsConstructor
public class StudentController {

    private final StudentService studentService;

    @PostMapping
    public ResponseEntity<StudentPinResponse> register(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                       @Valid @RequestBody StudentRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(studentService.register(storeId, userId, request));
    }

    @GetMapping
    public List<StudentResponse> getStudents(@PathVariable Long storeId,
                                             @RequestParam(required = false) StudentStatus status,
                                             @RequestParam(required = false) Long classId,
                                             @RequestParam(required = false) Long groupId,
                                             @RequestParam(required = false) String q) {
        return studentService.getStudents(storeId, status, classId, groupId, q);
    }

    // 보관 기간이 끝나 파기를 기다리는 학생 수 (목록·상세에서는 빠진다)
    @GetMapping("/purge-pending")
    public PurgePendingResponse getPurgePending(@PathVariable Long storeId) {
        return studentService.countPurgePending(storeId);
    }

    @GetMapping("/{studentId}")
    public StudentDetailResponse getStudent(@PathVariable Long storeId, @PathVariable Long studentId) {
        return studentService.getStudent(storeId, studentId);
    }

    @PatchMapping("/{studentId}")
    public StudentResponse update(@PathVariable Long storeId, @PathVariable Long studentId,
                                  @Valid @RequestBody StudentUpdateRequest request) {
        return studentService.update(storeId, studentId, request);
    }

    @PostMapping("/{studentId}/pin")
    public ResponseEntity<StudentPinResponse> reissuePin(@PathVariable Long storeId, @PathVariable Long studentId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(studentService.reissuePin(storeId, studentId));
    }

    @PostMapping("/{studentId}/leave")
    public StudentResponse leave(@PathVariable Long storeId, @PathVariable Long studentId) {
        return studentService.leave(storeId, studentId);
    }

    // 새 동의서를 받아 동의를 다시 기록 (지금 문안 버전). 철회한 학생을 되살리면 새 PIN이 담긴다 → no-store
    @PostMapping("/{studentId}/consents")
    public ResponseEntity<StudentDetailResponse> recordConsent(@PathVariable Long storeId, @PathVariable Long studentId,
                                                               @AuthenticationPrincipal Long userId,
                                                               @Valid @RequestBody PaperConsentRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(studentService.recordConsent(storeId, studentId, userId, request));
    }

    @PostMapping("/{studentId}/consents/withdraw")
    public StudentDetailResponse withdrawConsent(@PathVariable Long storeId, @PathVariable Long studentId,
                                                 @AuthenticationPrincipal Long userId,
                                                 @Valid @RequestBody ConsentWithdrawRequest request) {
        return studentService.withdrawConsent(storeId, studentId, userId, request);
    }
}
