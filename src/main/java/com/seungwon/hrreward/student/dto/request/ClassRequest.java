package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// teacherMemberId: 담당 강사 (이 학원의 근무 중 구성원). 비우면 담당 없음
public record ClassRequest(
        @NotBlank @Size(max = 50)
        String name,

        Long teacherMemberId
) {
}
