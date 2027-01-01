package com.seungwon.hrreward.studentaccount.controller;

import com.seungwon.hrreward.guardian.dto.response.LinkCodeIssuedResponse;
import com.seungwon.hrreward.studentaccount.dto.request.StudentAccountCodeIssueRequest;
import com.seungwon.hrreward.studentaccount.dto.response.AcademyStudentAccountResponse;
import com.seungwon.hrreward.studentaccount.dto.response.TemporaryPasswordResponse;
import com.seungwon.hrreward.studentaccount.service.StudentAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 원장·실장의 학생 계정 관리 (MANAGER 이상, 학원만, 설계 6.1·결정 8).
// 코드·임시 비밀번호 원문이 담긴 응답은 저장되지 않게 no-store
@RestController
@RequestMapping("/api/v1/stores/{storeId}/students/{studentId}")
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
@RequiredArgsConstructor
public class AcademyStudentAccountController {

    private final StudentAccountService accountService;

    @GetMapping("/account")
    public AcademyStudentAccountResponse getAccount(@PathVariable Long storeId, @PathVariable Long studentId) {
        return accountService.getForAcademy(storeId, studentId);
    }

    @PostMapping("/account-codes")
    public ResponseEntity<LinkCodeIssuedResponse> issueCode(@PathVariable Long storeId, @PathVariable Long studentId,
                                                            @AuthenticationPrincipal Long userId,
                                                            @Valid @RequestBody StudentAccountCodeIssueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(accountService.issueCode(storeId, studentId, userId));
    }

    @DeleteMapping("/account-codes/active")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeActiveCode(@PathVariable Long storeId, @PathVariable Long studentId) {
        accountService.revokeActiveCode(storeId, studentId);
    }

    @PostMapping("/account/password-reset")
    public ResponseEntity<TemporaryPasswordResponse> resetPassword(@PathVariable Long storeId,
                                                                   @PathVariable Long studentId) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(accountService.resetByAcademy(storeId, studentId));
    }

    @DeleteMapping("/account")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@PathVariable Long storeId, @PathVariable Long studentId) {
        accountService.unlinkByAcademy(storeId, studentId);
    }
}
