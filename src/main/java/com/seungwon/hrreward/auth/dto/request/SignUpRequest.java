package com.seungwon.hrreward.auth.dto.request;

import com.seungwon.hrreward.global.validation.ValidPassword;
import com.seungwon.hrreward.terms.dto.request.TermsAgreementRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SignUpRequest(
        @NotBlank @Email @Size(max = 255)
        String email,

        @ValidPassword
        String password,

        @NotBlank @Size(max = 50)
        String name,

        @NotBlank
        @Pattern(regexp = "^01[0-9]{8,9}$", message = "휴대폰 번호는 하이픈 없이 숫자만 입력해야 합니다.")
        String phone,

        // GET /terms로 받은 약관 중 동의한 것. 필수 약관 누락·버전 불일치는 TermsService가 확인한다
        @NotNull @Size(max = 10)
        List<@NotNull @Valid TermsAgreementRequest> agreedTerms
) {
}
