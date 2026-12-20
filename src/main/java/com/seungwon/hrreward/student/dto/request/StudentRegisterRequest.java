package com.seungwon.hrreward.student.dto.request;

import com.seungwon.hrreward.student.domain.Grade;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 학생 등록 = 서면 동의 기록과 함께 (설계 8.3 보수안). classIds는 등록하면서 바로 넣을 반 (선택).
 * birthDate·groupId는 선택 (설계 academy.md 15장)
 */
public record StudentRegisterRequest(
        @NotBlank @Size(max = 50)
        String name,

        @NotNull
        Grade grade,

        @Past
        LocalDate birthDate,

        Long groupId,

        @Size(max = 10)
        List<@NotNull Long> classIds,

        @NotNull @Valid
        PaperConsentRequest consent
) {
}
