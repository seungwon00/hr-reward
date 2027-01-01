package com.seungwon.hrreward.studentaccount.dto.request;

import jakarta.validation.constraints.NotBlank;

// 학생 본인의 계정 삭제 (SELF 계정만). 현재 비밀번호로 본인을 확인한다
public record StudentAccountDeleteRequest(
        @NotBlank
        String password
) {
}
