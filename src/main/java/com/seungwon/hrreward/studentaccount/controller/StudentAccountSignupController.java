package com.seungwon.hrreward.studentaccount.controller;

import com.seungwon.hrreward.global.web.ClientIpResolver;
import com.seungwon.hrreward.studentaccount.domain.StudentAccountConsentText;
import com.seungwon.hrreward.studentaccount.dto.request.StudentAccountSignupRequest;
import com.seungwon.hrreward.studentaccount.dto.response.StudentAccountConsentFormResponse;
import com.seungwon.hrreward.studentaccount.dto.response.StudentAccountSignupResponse;
import com.seungwon.hrreward.studentaccount.service.StudentAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 만 14세 이상 학생의 본인 가입 (로그인 없이, 원장이 발급한 학생 연결 코드가 증명. 틀린 코드는 IP별 제한)
@RestController
@RequestMapping("/api/v1/student-accounts")
@RequiredArgsConstructor
public class StudentAccountSignupController {

    private final StudentAccountService accountService;
    private final ClientIpResolver clientIpResolver;

    @GetMapping("/consent-form")
    public StudentAccountConsentFormResponse getConsentForm() {
        return StudentAccountConsentFormResponse.from(StudentAccountConsentText.SELF);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StudentAccountSignupResponse signUp(@Valid @RequestBody StudentAccountSignupRequest request,
                                               HttpServletRequest httpRequest) {
        return accountService.signUpWithCode(request, clientIpResolver.resolve(httpRequest));
    }
}
