package com.seungwon.hrreward.kiosk.dto.response;

import com.seungwon.hrreward.kiosk.domain.KioskDevice;
import com.seungwon.hrreward.kiosk.domain.KioskDeviceStatus;

import java.time.LocalDateTime;

/**
 * 원장 화면의 태블릿 한 대. lastSeenAt은 1분 단위로만 갱신된다 (학원 밖에서 쓰이는지 짐작하는 용도)
 */
public record KioskDeviceResponse(Long deviceId, String name, KioskDeviceStatus status,
                                  LocalDateTime pairingExpiresAt, LocalDateTime pairedAt, LocalDateTime lastSeenAt,
                                  LocalDateTime lockedAt, LocalDateTime revokedAt) {

    public static KioskDeviceResponse from(KioskDevice device) {
        return new KioskDeviceResponse(device.getId(), device.getName(), device.getStatus(),
                device.getPairingExpiresAt(), device.getPairedAt(), device.getLastSeenAt(),
                device.getLockedAt(), device.getRevokedAt());
    }
}
