package com.seungwon.hrreward.studentaccount.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

// 원장·실장이 학생 연결 코드를 발급하며 학생이 만 14세 이상인지 확인했다 (필수 체크)
public record StudentAccountCodeIssueRequest(
        @NotNull @AssertTrue(message = "학생이 만 14세 이상인지 확인해 주세요.")
        Boolean ageConfirmed
) {
}
