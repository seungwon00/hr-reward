package com.seungwon.hrreward.kiosk.service;

import com.seungwon.hrreward.global.auth.KioskDeviceAuthenticator;
import com.seungwon.hrreward.global.auth.KioskPrincipal;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.ratelimit.FailureAttempt;
import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;
import com.seungwon.hrreward.kiosk.domain.KioskDevice;
import com.seungwon.hrreward.kiosk.domain.KioskDeviceStatus;
import com.seungwon.hrreward.kiosk.domain.PairingCode;
import com.seungwon.hrreward.kiosk.dto.request.KioskDeviceRequest;
import com.seungwon.hrreward.kiosk.dto.response.KioskDeviceResponse;
import com.seungwon.hrreward.kiosk.dto.response.KioskMeResponse;
import com.seungwon.hrreward.kiosk.dto.response.KioskPairingCodeResponse;
import com.seungwon.hrreward.kiosk.repository.KioskDeviceRepository;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreStatus;
import com.seungwon.hrreward.store.domain.StoreType;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.service.AcademySettingsService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 학원 출석 태블릿의 추가·연결·사용 중지·잠금 해제와 매 요청 자격 확인 (설계 academy.md 4.2).
 * 연결 코드와 자격 토큰은 원문을 저장하지 않는다 (SHA-256)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class KioskDeviceService implements KioskDeviceAuthenticator {

    private final KioskDeviceRepository deviceRepository;
    private final StoreService storeService;
    private final UserService userService;
    private final AcademySettingsService settingsService;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    @Transactional
    public KioskPairingCodeResponse add(Long storeId, Long userId, KioskDeviceRequest request) {
        Store store = storeService.requireAcademy(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        String code = PairingCode.random();
        KioskDevice device = KioskDevice.register(store, request.name(), userService.getReference(userId),
                SecureTokens.sha256(code), now);
        saveWithCode(device);
        return new KioskPairingCodeResponse(KioskDeviceResponse.from(device), code, device.getPairingExpiresAt());
    }

    public List<KioskDeviceResponse> getDevices(Long storeId) {
        storeService.requireAcademy(storeId);
        return deviceRepository.findByStore(storeId).stream().map(KioskDeviceResponse::from).toList();
    }

    // 연결 코드 재발급: 만료됐거나, 연결된 태블릿을 다시 연결할 때 (기존 자격은 바로 무효)
    @Transactional
    public KioskPairingCodeResponse reissuePairingCode(Long storeId, Long deviceId) {
        storeService.requireAcademy(storeId);
        KioskDevice device = getDeviceOf(storeId, deviceId);
        String code = PairingCode.random();
        device.reissuePairingCode(SecureTokens.sha256(code), LocalDateTime.now(clock));
        saveWithCode(device);
        return new KioskPairingCodeResponse(KioskDeviceResponse.from(device), code, device.getPairingExpiresAt());
    }

    @Transactional
    public KioskDeviceResponse revoke(Long storeId, Long deviceId, Long userId) {
        storeService.requireAcademy(storeId);
        KioskDevice device = getDeviceOf(storeId, deviceId);
        device.revoke(userService.getReference(userId), LocalDateTime.now(clock));
        return KioskDeviceResponse.from(device);
    }

    // 잠금 해제: PIN 실패 횟수도 처음부터 다시 센다 (그대로 두면 다음 실패에 바로 다시 잠긴다)
    @Transactional
    public KioskDeviceResponse unlock(Long storeId, Long deviceId) {
        storeService.requireAcademy(storeId);
        KioskDevice device = getDeviceOf(storeId, deviceId);
        device.unlock();
        KioskPinLimits.of(deviceId).forEach(rateLimiter::reset);
        return KioskDeviceResponse.from(device);
    }

    /**
     * 태블릿이 연결 코드를 입력한다 (인증 전 공개 경로). 틀린 코드·만료·이미 쓴 코드는 구분 없이 D001이고 IP별로 센다.
     *
     * @return 쿠키에 담을 자격 토큰 원문과 첫 화면 정보
     */
    @Transactional
    public Paired pair(String rawCode, String clientIp) {
        FailureAttempt attempt = rateLimiter.beginFailureAttempt(new Limit(RateLimitPolicy.KIOSK_PAIR_FAILURE_IP, clientIp));
        LocalDateTime now = LocalDateTime.now(clock);
        KioskDevice device = deviceRepository.findByPairingCodeHash(SecureTokens.sha256(PairingCode.normalize(rawCode)))
                .filter(d -> d.canPairAt(now) && isUsable(d.getStore()))
                .orElseThrow(() -> new BusinessException(ErrorCode.KIOSK_PAIRING_CODE_INVALID));
        attempt.succeeded();
        String token = SecureTokens.generate();
        device.pair(SecureTokens.sha256(token), now);
        return new Paired(token, toMe(device));
    }

    public KioskMeResponse getMe(KioskPrincipal principal) {
        return toMe(deviceRepository.findById(principal.deviceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.KIOSK_DEVICE_UNAUTHORIZED)));
    }

    /**
     * 매 요청 자격 확인 (KioskAuthenticationFilter). 사용 중인 단말이고 학원이 운영 중일 때만 통과한다.
     * 사용 중지·다시 연결로 토큰이 바뀌었거나 학원이 문을 닫았으면 D002, 잠겼으면 D003
     */
    @Override
    @Transactional
    public KioskPrincipal authenticate(String token) {
        KioskDevice device = deviceRepository.findByTokenHash(SecureTokens.sha256(token))
                .filter(d -> isUsable(d.getStore()))
                .orElseThrow(() -> new BusinessException(ErrorCode.KIOSK_DEVICE_UNAUTHORIZED));
        if (device.getStatus() == KioskDeviceStatus.LOCKED) {
            throw new BusinessException(ErrorCode.KIOSK_DEVICE_LOCKED);
        }
        device.touch(LocalDateTime.now(clock));
        return new KioskPrincipal(device.getId(), device.getStore().getId());
    }

    // PIN 하루 실패 한도를 넘은 단말을 잠근다. 요청 자체는 실패로 끝나므로(롤백) 따로 커밋한다
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void lock(Long deviceId) {
        deviceRepository.findById(deviceId).ifPresent(d -> d.lock(LocalDateTime.now(clock)));
    }

    private KioskMeResponse toMe(KioskDevice device) {
        Store store = device.getStore();
        return new KioskMeResponse(store.getName(), device.getName(),
                settingsService.getOrDefault(store.getId()).getPinLength());
    }

    private static boolean isUsable(Store store) {
        return store.getStatus() == StoreStatus.ACTIVE && store.getType() == StoreType.ACADEMY;
    }

    // 연결 코드 해시는 전체에서 유일(DB 유니크): 공개 경로에서 코드만으로 단말을 찾는다. 31^8이라 겹칠 일은 사실상 없다
    private void saveWithCode(KioskDevice device) {
        deviceRepository.saveAndFlush(device);
    }

    // 다른 학원의 태블릿이면 존재를 드러내지 않도록 404
    private KioskDevice getDeviceOf(Long storeId, Long deviceId) {
        return deviceRepository.findByIdAndStoreId(deviceId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.KIOSK_DEVICE_NOT_FOUND));
    }

    public record Paired(String token, KioskMeResponse me) {
    }
}
