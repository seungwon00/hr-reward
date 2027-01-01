package com.seungwon.hrreward.studentaccount.dto.request;

import com.seungwon.hrreward.global.validation.ValidPassword;
import com.seungwon.hrreward.user.domain.LoginId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// 보호자가 만 14세 미만 자녀의 학생 계정을 만든다. consentVersion = 화면에 보여 준 보호자용 안내 버전
public record StudentAccountCreateRequest(
        @NotBlank @Pattern(regexp = LoginId.PATTERN, message = LoginId.MESSAGE)
        String loginId,

        @ValidPassword
        String password,

        @NotBlank
        String consentVersion
) {

    // 검증 전에 trim·소문자로 맞춘다 (DB CHECK와 같은 규칙으로 검사)
    public StudentAccountCreateRequest {
        loginId = LoginId.normalize(loginId);
    }
}
