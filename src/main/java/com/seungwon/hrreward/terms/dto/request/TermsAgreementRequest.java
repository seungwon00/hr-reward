package com.seungwon.hrreward.terms.dto.request;

import com.seungwon.hrreward.terms.domain.TermsType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 가입 화면이 GET /terms로 받은 type·version을 그대로 보낸다
public record TermsAgreementRequest(
        @NotNull
        TermsType type,

        @NotBlank @Size(max = 20)
        String version
) {
}
