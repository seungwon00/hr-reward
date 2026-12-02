package com.seungwon.hrreward.schedule.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

// 시각은 Asia/Seoul 로컬 시각 (예: 2026-12-07T22:00:00). 범위·휴게시간 규칙은 도메인(WorkSchedule)에서 검사한다
public record ScheduleCreateRequest(
        @NotNull
        Long memberId,
        @NotNull
        LocalDateTime startAt,
        @NotNull
        LocalDateTime endAt,
        // 휴게시간(분)
        @NotNull
        Integer breakMinutes
) {
}
