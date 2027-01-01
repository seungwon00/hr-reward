package com.seungwon.hrreward.studentaccount.dto.request;

import com.seungwon.hrreward.global.validation.ValidPassword;
import jakarta.validation.constraints.NotBlank;

// 학생 본인의 비밀번호 변경 (SELF 계정만). 현재 비밀번호로 본인을 확인한다
public record StudentPasswordChangeRequest(
        @NotBlank
        String currentPassword,

        @ValidPassword
        String newPassword
) {
}
