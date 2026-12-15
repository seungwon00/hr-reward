package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 보호자가 동의 철회를 요청했다는 기록. 누가 요청했는지(보호자 이름)는 필수
public record ConsentWithdrawRequest(
        @NotBlank @Size(max = 50)
        String guardianName,

        @Size(max = 200)
        String evidenceNote
) {
}
