package com.seungwon.hrreward.auth.dto.request;

import com.seungwon.hrreward.global.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetConfirmRequest(
        // 메일 링크의 토큰 (Base64URL 43자). 길이 상한은 비정상 입력 차단용
        @NotBlank @Size(max = 100)
        String token,

        @ValidPassword
        String newPassword
) {
}
