package com.seungwon.hrreward.kiosk.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 이름 확인 화면에서 받은 확인 번호 */
public record KioskConfirmRequest(@NotBlank @Size(max = 64) String confirmId) {
}
