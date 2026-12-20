package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// 소속 반 만들기·이름 바꾸기
public record StudentGroupRequest(
        @NotBlank @Size(max = 50)
        String name
) {
}
