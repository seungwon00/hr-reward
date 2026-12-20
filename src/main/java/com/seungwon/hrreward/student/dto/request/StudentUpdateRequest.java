package com.seungwon.hrreward.student.dto.request;

import com.seungwon.hrreward.student.domain.Grade;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

// 학생 정보 수정. birthDate·groupId는 선택이고 비우면(null) 지운다
public record StudentUpdateRequest(
        @NotBlank @Size(max = 50)
        String name,

        @NotNull
        Grade grade,

        @Past
        LocalDate birthDate,

        Long groupId
) {
}
