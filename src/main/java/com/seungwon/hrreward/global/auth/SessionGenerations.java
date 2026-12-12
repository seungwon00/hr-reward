package com.seungwon.hrreward.global.auth;

/**
 * 사용자의 현재 세션 세대. 액세스 토큰 검증(JwtAuthenticationFilter)이 토큰에 담긴 세대와 비교한다.
 * 구현은 auth 도메인(SessionService)에 있고, 필터는 이 인터페이스만 안다
 */
public interface SessionGenerations {

    /**
     * @throws com.seungwon.hrreward.global.exception.BusinessException 사용자가 없으면 INVALID_TOKEN
     * @throws org.springframework.dao.DataAccessException Redis·DB에 연결할 수 없으면 (호출한 쪽이 503으로 응답)
     */
    long current(Long userId);
}
