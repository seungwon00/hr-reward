package com.seungwon.hrreward.kiosk.service;

import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;

import java.util.List;

/**
 * 태블릿 PIN 실패 제한 (설계 academy.md 7.1). 맞는 학생이 없는 입력만 단말별로 센다.
 * 1분 5회·1시간 20회는 잠시 기다리게 하고(429), 24시간 50회를 넘으면 단말을 잠근다(423, 원장이 해제)
 */
final class KioskPinLimits {

    private KioskPinLimits() {
    }

    static Limit day(Long deviceId) {
        return new Limit(RateLimitPolicy.KIOSK_PIN_FAILURE_DEVICE_DAY, key(deviceId));
    }

    static Limit[] burst(Long deviceId) {
        return new Limit[]{
                new Limit(RateLimitPolicy.KIOSK_PIN_FAILURE_DEVICE_SHORT, key(deviceId)),
                new Limit(RateLimitPolicy.KIOSK_PIN_FAILURE_DEVICE, key(deviceId))};
    }

    static List<Limit> of(Long deviceId) {
        Limit[] burst = burst(deviceId);
        return List.of(burst[0], burst[1], day(deviceId));
    }

    private static String key(Long deviceId) {
        return "device:" + deviceId;
    }
}
