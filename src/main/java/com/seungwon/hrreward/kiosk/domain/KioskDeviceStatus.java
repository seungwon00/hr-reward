package com.seungwon.hrreward.kiosk.domain;

/**
 * PAIRING(연결 코드 발급, 태블릿 입력 대기) → ACTIVE → LOCKED(PIN 실패 누적, 원장이 해제) / REVOKED(사용 중지, 끝)
 */
public enum KioskDeviceStatus {
    PAIRING,
    ACTIVE,
    LOCKED,
    REVOKED
}
