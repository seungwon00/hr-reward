package com.seungwon.hrreward.studentaccount.dto.request;

import com.seungwon.hrreward.global.validation.ValidPassword;

// 보호자가 학생 계정(GUARDIAN) 비밀번호를 새로 정한다
public record StudentAccountPasswordRequest(
        @ValidPassword
        String password
) {
}
