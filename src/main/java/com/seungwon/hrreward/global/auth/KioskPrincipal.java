package com.seungwon.hrreward.global.auth;

/**
 * 학원 출석 태블릿으로 인증된 요청의 주체. 사람이 아니라 단말이며, 그 학원의 태블릿 API(/api/v1/kiosk/**)에만 닿는다
 */
public record KioskPrincipal(Long deviceId, Long storeId) {
}
