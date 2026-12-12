package com.seungwon.hrreward.auth.controller;

import com.seungwon.hrreward.auth.dto.request.EmailVerificationRequest;
import com.seungwon.hrreward.auth.service.EmailVerificationService;
import com.seungwon.hrreward.global.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

// 로그인한 사용자 본인의 이메일 인증 (인증 필요: SecurityConfig의 anyRequest().authenticated())
@RestController
@RequestMapping("/api/v1/auth/email-verification")
@RequiredArgsConstructor
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/send")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void send(@AuthenticationPrincipal Long userId, HttpServletRequest httpRequest) {
        emailVerificationService.resend(userId, clientIpResolver.resolve(httpRequest));
    }

    @PostMapping("/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@AuthenticationPrincipal Long userId, @Valid @RequestBody EmailVerificationRequest request,
                       HttpServletRequest httpRequest) {
        emailVerificationService.verify(userId, request.code(), clientIpResolver.resolve(httpRequest));
    }
}
