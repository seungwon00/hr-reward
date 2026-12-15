package com.seungwon.hrreward.student.dto.request;

import com.seungwon.hrreward.student.domain.Grade;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StudentUpdateRequest(
        @NotBlank @Size(max = 50)
        String name,

        @NotNull
        Grade grade
) {
}
