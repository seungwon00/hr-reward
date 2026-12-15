package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

// classId가 없으면 학원 전체 휴원
public record AcademyHolidayRequest(
        @NotNull
        LocalDate date,

        Long classId,

        @Size(max = 50)
        String reason
) {
}
