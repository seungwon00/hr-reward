package com.seungwon.hrreward.studentaccount.controller;

import com.seungwon.hrreward.studentaccount.dto.request.StudentAccountCreateRequest;
import com.seungwon.hrreward.studentaccount.dto.request.StudentAccountPasswordRequest;
import com.seungwon.hrreward.studentaccount.dto.response.StudentAccountConsentFormResponse;
import com.seungwon.hrreward.studentaccount.dto.response.StudentAccountResponse;
import com.seungwon.hrreward.studentaccount.service.StudentAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 보호자의 자녀 학생 계정 (설계 6.5, 결정 4·8). 권한은 자녀 연결로만 (서비스, 실패 404 G003).
// 보호자가 만든 계정(GUARDIAN)만 재설정·정지·삭제할 수 있고, 학생 본인이 만든 계정(SELF)은 조회만 (L004)
@RestController
@RequestMapping("/api/v1/guardian")
@RequiredArgsConstructor
public class GuardianStudentAccountController {

    private final StudentAccountService accountService;

    @GetMapping("/children/{studentId}/account/consent-form")
    public StudentAccountConsentFormResponse getConsentForm(@AuthenticationPrincipal Long userId,
                                                            @PathVariable Long studentId) {
        return accountService.getGuardianConsentForm(userId, studentId);
    }

    /** 없으면 204 */
    @GetMapping("/children/{studentId}/account")
    public ResponseEntity<StudentAccountResponse> getAccount(@AuthenticationPrincipal Long userId,
                                                             @PathVariable Long studentId) {
        return accountService.getForGuardian(userId, studentId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/children/{studentId}/account")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentAccountResponse create(@AuthenticationPrincipal Long userId, @PathVariable Long studentId,
                                         @Valid @RequestBody StudentAccountCreateRequest request) {
        return accountService.createByGuardian(userId, studentId, request);
    }

    @PostMapping("/children/{studentId}/account/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@AuthenticationPrincipal Long userId, @PathVariable Long studentId,
                              @Valid @RequestBody StudentAccountPasswordRequest request) {
        accountService.resetByGuardian(userId, studentId, request.password());
    }

    @PostMapping("/children/{studentId}/account/suspend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void suspend(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        accountService.suspendByGuardian(userId, studentId);
    }

    @PostMapping("/children/{studentId}/account/resume")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resume(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        accountService.resumeByGuardian(userId, studentId);
    }

    @DeleteMapping("/children/{studentId}/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        accountService.deleteByGuardian(userId, studentId);
    }
}
