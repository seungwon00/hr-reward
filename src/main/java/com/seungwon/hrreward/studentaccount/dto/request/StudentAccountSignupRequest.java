package com.seungwon.hrreward.studentaccount.dto.request;

import com.seungwon.hrreward.global.validation.ValidPassword;
import com.seungwon.hrreward.user.domain.LoginId;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// 만 14세 이상 학생이 학원에서 받은 학생 연결 코드로 자기 학생 계정을 만든다
public record StudentAccountSignupRequest(
        @NotBlank @Size(max = 20)
        String code,

        @NotBlank @Pattern(regexp = LoginId.PATTERN, message = LoginId.MESSAGE)
        String loginId,

        @ValidPassword
        String password,

        @NotNull @AssertTrue(message = "만 14세 이상인지 확인해 주세요.")
        Boolean selfAgeConfirmed,

        // 화면에 보여 준 본인용 안내 버전
        @NotBlank
        String consentVersion
) {

    public StudentAccountSignupRequest {
        loginId = LoginId.normalize(loginId);
    }
}
