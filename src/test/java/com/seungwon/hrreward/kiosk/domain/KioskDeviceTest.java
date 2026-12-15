package com.seungwon.hrreward.kiosk.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KioskDeviceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 3, 2, 10, 0);

    @Test
    void pairingCodeIsValidForTenMinutesAndOnlyOnce() {
        KioskDevice device = KioskDevice.register(null, " 입구 ", null, "code", NOW);

        assertThat(device.getName()).isEqualTo("입구");
        assertThat(device.canPairAt(NOW.plusMinutes(9).plusSeconds(59))).isTrue();
        assertThat(device.canPairAt(NOW.plusMinutes(10))).isFalse();

        device.pair("token", NOW.plusMinutes(1));
        assertThat(device.getStatus()).isEqualTo(KioskDeviceStatus.ACTIVE);
        assertThat(device.getPairingCodeHash()).isNull();
        assertThatThrownBy(() -> device.pair("token2", NOW.plusMinutes(2))).isInstanceOf(BusinessException.class);
    }

    @Test
    void lockAndUnlock() {
        KioskDevice device = paired();

        device.lock(NOW);
        assertThat(device.getStatus()).isEqualTo(KioskDeviceStatus.LOCKED);
        assertThat(device.getLockedAt()).isEqualTo(NOW);

        device.unlock();
        assertThat(device.getStatus()).isEqualTo(KioskDeviceStatus.ACTIVE);
        assertThat(device.getLockedAt()).isNull();
        assertThatThrownBy(device::unlock).isInstanceOf(BusinessException.class);
    }

    @Test
    void revokedIsFinal() {
        KioskDevice device = paired();
        device.lock(NOW);

        device.revoke(null, NOW);

        assertThat(device.getStatus()).isEqualTo(KioskDeviceStatus.REVOKED);
        assertThat(device.getTokenHash()).isNull();
        assertThat(device.getLockedAt()).isNull();
        assertThatThrownBy(() -> device.reissuePairingCode("code", NOW)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> device.revoke(null, NOW)).isInstanceOf(BusinessException.class);
    }

    @Test
    void repairingDropsTheOldCredential() {
        KioskDevice device = paired();

        device.reissuePairingCode("code2", NOW);

        assertThat(device.getStatus()).isEqualTo(KioskDeviceStatus.PAIRING);
        assertThat(device.getTokenHash()).isNull();
    }

    @Test
    void lastSeenIsWrittenAtMostOnceAMinute() {
        KioskDevice device = paired();

        device.touch(NOW.plusSeconds(59));
        assertThat(device.getLastSeenAt()).isEqualTo(NOW);
        device.touch(NOW.plusMinutes(1));
        assertThat(device.getLastSeenAt()).isEqualTo(NOW.plusMinutes(1));
    }

    private static KioskDevice paired() {
        KioskDevice device = KioskDevice.register(null, "입구", null, "code", NOW);
        device.pair("token", NOW);
        return device;
    }
}
