package com.seungwon.hrreward.auth.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record EmailVerificationRequest(
        @NotNull
        @Pattern(regexp = "^\\d{6}$", message = "인증 코드는 숫자 6자리입니다.")
        String code
) {
}
