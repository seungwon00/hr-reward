package com.seungwon.hrreward.studentattendance.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/** 원장·실장이 방문을 직접 추가 (태블릿을 못 쓴 날). 등원·하원 모두 필요 */
public record StudentVisitRequest(@NotNull Long studentId, @NotNull LocalDateTime checkInAt,
                                  @NotNull LocalDateTime checkOutAt) {
}
