package com.seungwon.hrreward.schedule.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

// 복사 대상 주의 월요일. 그 전 주(weekStart - 7일 ~ weekStart - 1일)의 일정을 복사한다
public record ScheduleCopyRequest(
        @NotNull
        LocalDate weekStart
) {
}
