package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 반 시간표 교체: effectiveFrom부터 slots가 시간표가 된다. 그 전날까지는 예전 시간표 그대로.
 * slots가 비어 있으면 effectiveFrom부터 수업 없음
 */
public record ClassScheduleRequest(
        @NotNull
        LocalDate effectiveFrom,

        @NotNull @Size(max = 21) @Valid
        List<@NotNull Slot> slots
) {

    public record Slot(
            // 1 = 월요일 ... 7 = 일요일
            @NotNull @Min(1) @Max(7)
            Integer dayOfWeek,

            @NotNull
            LocalTime startTime,

            @NotNull
            LocalTime endTime
    ) {
    }
}
