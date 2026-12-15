package com.seungwon.hrreward.kiosk.dto.response;

import java.time.LocalDateTime;

/**
 * 발급 직후 한 번만 내려 주는 연결 코드 원문 (서버는 해시만 저장). 10분 동안 1번 쓸 수 있다
 */
public record KioskPairingCodeResponse(KioskDeviceResponse device, String pairingCode, LocalDateTime expiresAt) {
}
