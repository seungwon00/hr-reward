package com.seungwon.hrreward.kiosk.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 학원 출석 태블릿 (설계 academy.md 4.2). 연결 코드와 자격 토큰은 SHA-256 해시만 갖는다.
 * 자격은 HttpOnly 쿠키로 태블릿에만 있고, 매 요청 이 행의 상태로 확인한다
 */
@Getter
@Entity
@Table(name = "kiosk_devices")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KioskDevice extends BaseTimeEntity {

    public static final Duration PAIRING_VALIDITY = Duration.ofMinutes(10);
    // 마지막 접속 시각은 이 간격보다 자주 쓰지 않는다 (요청마다 쓰기 방지)
    static final Duration LAST_SEEN_RESOLUTION = Duration.ofMinutes(1);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "name", nullable = false, length = 30)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private KioskDeviceStatus status;

    @Column(name = "pairing_code_hash", length = 64)
    private String pairingCodeHash;

    @Column(name = "pairing_expires_at")
    private LocalDateTime pairingExpiresAt;

    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @Column(name = "paired_at")
    private LocalDateTime pairedAt;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    @Column(name = "locked_at")
    private LocalDateTime lockedAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revoked_by")
    private User revokedBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    private KioskDevice(Store store, String name, User createdBy) {
        this.store = store;
        this.name = name.strip();
        this.createdBy = createdBy;
    }

    /** 원장·실장이 태블릿을 추가한다. 연결 코드를 바로 발급한 PAIRING 상태 */
    public static KioskDevice register(Store store, String name, User createdBy, String pairingCodeHash,
                                       LocalDateTime now) {
        KioskDevice device = new KioskDevice(store, name, createdBy);
        device.startPairing(pairingCodeHash, now);
        return device;
    }

    /**
     * 연결 코드를 (다시) 발급한다. 연결 중인 태블릿이면 기존 자격이 바로 무효가 된다 (브라우저 데이터를 지운 태블릿을 다시 연결할 때).
     * 잠긴 태블릿은 먼저 잠금을 풀고, 사용 중지한 태블릿은 새로 추가한다
     */
    public void reissuePairingCode(String pairingCodeHash, LocalDateTime now) {
        if (status != KioskDeviceStatus.PAIRING && status != KioskDeviceStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.KIOSK_DEVICE_STATE_INVALID);
        }
        startPairing(pairingCodeHash, now);
    }

    public boolean canPairAt(LocalDateTime now) {
        return status == KioskDeviceStatus.PAIRING && now.isBefore(pairingExpiresAt);
    }

    /** 태블릿이 연결 코드를 입력했다. 코드는 1회용이라 지운다 */
    public void pair(String tokenHash, LocalDateTime now) {
        if (!canPairAt(now)) {
            throw new BusinessException(ErrorCode.KIOSK_PAIRING_CODE_INVALID);
        }
        this.status = KioskDeviceStatus.ACTIVE;
        this.pairingCodeHash = null;
        this.pairingExpiresAt = null;
        this.tokenHash = tokenHash;
        this.pairedAt = now;
        this.lastSeenAt = now;
    }

    /** 하루 PIN 실패 한도를 넘었다. 원장이 풀 때까지 PIN을 받지 않는다 */
    public void lock(LocalDateTime now) {
        if (status == KioskDeviceStatus.ACTIVE) {
            this.status = KioskDeviceStatus.LOCKED;
            this.lockedAt = now;
        }
    }

    public void unlock() {
        if (status != KioskDeviceStatus.LOCKED) {
            throw new BusinessException(ErrorCode.KIOSK_DEVICE_STATE_INVALID);
        }
        this.status = KioskDeviceStatus.ACTIVE;
        this.lockedAt = null;
    }

    /** 사용 중지 (분실·교체). 되돌리지 않는다: 다시 쓰려면 새로 추가해 연결한다 */
    public void revoke(User by, LocalDateTime now) {
        if (status == KioskDeviceStatus.REVOKED) {
            throw new BusinessException(ErrorCode.KIOSK_DEVICE_STATE_INVALID);
        }
        this.status = KioskDeviceStatus.REVOKED;
        this.pairingCodeHash = null;
        this.pairingExpiresAt = null;
        this.tokenHash = null;
        this.lockedAt = null;
        this.revokedAt = now;
        this.revokedBy = by;
    }

    /** 자격으로 들어온 요청: 마지막 접속 시각을 1분 단위로만 갱신한다 */
    public void touch(LocalDateTime now) {
        if (lastSeenAt == null || !now.isBefore(lastSeenAt.plus(LAST_SEEN_RESOLUTION))) {
            this.lastSeenAt = now;
        }
    }

    private void startPairing(String pairingCodeHash, LocalDateTime now) {
        this.status = KioskDeviceStatus.PAIRING;
        this.pairingCodeHash = pairingCodeHash;
        this.pairingExpiresAt = now.plus(PAIRING_VALIDITY);
        this.tokenHash = null;
    }
}
