package com.seungwon.hrreward.global.auth;

/**
 * 태블릿 자격 쿠키 값으로 단말을 확인한다 (구현: kiosk 도메인).
 * 사용 중이 아니면 BusinessException: 없음·폐기·학원 종료는 D002, 잠김은 D003
 */
public interface KioskDeviceAuthenticator {

    KioskPrincipal authenticate(String token);
}
