package com.seungwon.hrreward.auth.controller;

import com.seungwon.hrreward.auth.dto.request.PasswordResetConfirmRequest;
import com.seungwon.hrreward.auth.dto.request.PasswordResetRequest;
import com.seungwon.hrreward.auth.service.PasswordResetService;
import com.seungwon.hrreward.global.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/password-reset")
@RequiredArgsConstructor
public class PasswordResetController {

    private final PasswordResetService passwordResetService;
    private final ClientIpResolver clientIpResolver;

    // 계정 유무와 관계없이 항상 202 (빈 본문)
    @PostMapping("/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void request(@Valid @RequestBody PasswordResetRequest request, HttpServletRequest httpRequest) {
        passwordResetService.requestReset(request.email(), clientIpResolver.resolve(httpRequest));
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@Valid @RequestBody PasswordResetConfirmRequest request, HttpServletRequest httpRequest) {
        passwordResetService.confirmReset(request.token(), request.newPassword(), clientIpResolver.resolve(httpRequest));
    }
}
