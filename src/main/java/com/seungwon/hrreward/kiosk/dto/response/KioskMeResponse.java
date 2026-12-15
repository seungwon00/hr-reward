package com.seungwon.hrreward.kiosk.dto.response;

/**
 * 태블릿 첫 화면 정보. pinLength는 지금 새로 발급하는 PIN 길이 (예전에 받은 다른 길이 PIN도 입력할 수 있다)
 */
public record KioskMeResponse(String academyName, String deviceName, int pinLength) {
}
