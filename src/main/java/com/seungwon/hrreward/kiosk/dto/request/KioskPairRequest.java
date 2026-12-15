package com.seungwon.hrreward.kiosk.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 태블릿이 입력한 연결 코드 (하이픈·공백·대소문자 무시) */
public record KioskPairRequest(@NotBlank @Size(max = 20) String code) {
}
