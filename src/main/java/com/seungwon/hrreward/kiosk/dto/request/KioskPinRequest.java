package com.seungwon.hrreward.kiosk.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 학생이 누른 PIN (4자리 또는 6자리 숫자) */
public record KioskPinRequest(@NotNull @Pattern(regexp = "[0-9]{4}|[0-9]{6}") String pin) {
}
