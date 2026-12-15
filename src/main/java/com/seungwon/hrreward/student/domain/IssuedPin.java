package com.seungwon.hrreward.student.domain;

/**
 * 새로 만든 PIN. 원문(pin)은 응답으로 한 번만 보여 주고 저장하지 않는다. 저장은 hmac만
 */
public record IssuedPin(String pin, String hmac, int keyVersion) {
}
