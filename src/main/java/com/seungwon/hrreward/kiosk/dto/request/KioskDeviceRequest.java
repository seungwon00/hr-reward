package com.seungwon.hrreward.kiosk.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 태블릿 추가: "입구 태블릿" 같은 구분용 이름 */
public record KioskDeviceRequest(@NotBlank @Size(max = 30) String name) {
}
