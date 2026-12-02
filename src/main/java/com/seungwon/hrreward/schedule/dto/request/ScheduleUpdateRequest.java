package com.seungwon.hrreward.schedule.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

// 직원은 바꿀 수 없다 (삭제 후 다시 등록)
public record ScheduleUpdateRequest(
        @NotNull
        LocalDateTime startAt,
        @NotNull
        LocalDateTime endAt,
        // 휴게시간(분)
        @NotNull
        Integer breakMinutes
) {
}
