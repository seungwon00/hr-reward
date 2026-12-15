package com.seungwon.hrreward.studentattendance.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/** 방문 시각 수정 (판정용 시각만 바뀐다). 하원 기록 없이 닫힌 방문은 하원을 비워 둘 수 있다 */
public record StudentVisitCorrectionRequest(@NotNull LocalDateTime checkInAt, LocalDateTime checkOutAt) {
}
