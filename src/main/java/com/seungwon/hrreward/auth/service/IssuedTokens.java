package com.seungwon.hrreward.auth.service;

import java.time.Duration;

/**
 * 로그인·재발급 결과. 서비스는 토큰을 어떻게 전달할지(쿠키, 본문) 모르고, 컨트롤러가 정한다.
 * 웹은 리프레시 토큰을 HttpOnly 쿠키로, 나중에 만들 앱 전용 엔드포인트는 본문으로 (설계 문서 6장)
 *
 * @param persistent "로그인 유지". true면 만료가 있는 쿠키, false면 세션 쿠키
 */
public record IssuedTokens(
        String accessToken,
        String refreshToken,
        boolean persistent,
        Duration accessTokenValidity
) {
}
