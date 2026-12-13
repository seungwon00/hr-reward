package com.seungwon.hrreward.global.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 리프레시 토큰 쿠키의 속성을 한곳에서 정한다 (설계 문서 docs/design/httponly-cookie.md 1장).
 * <ul>
 *   <li>HttpOnly: 자바스크립트가 읽을 수 없다 (XSS로 토큰을 훔쳐 밖에서 쓰지 못하게)</li>
 *   <li>SameSite=Strict: 다른 사이트에서 시작한 요청에는 붙지 않는다</li>
 *   <li>Path=/api/v1/auth: 인증 API에만 붙는다</li>
 *   <li>Domain 없음: API 호스트에만 묶인다</li>
 *   <li>로그인 유지면 Max-Age(14일), 아니면 세션 쿠키</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class RefreshTokenCookies {

    public static final String NAME = "hr_rt";
    public static final String PATH = "/api/v1/auth";
    private static final String SAME_SITE = "Strict";

    private final JwtProperties jwtProperties;
    private final RefreshCookieProperties cookieProperties;

    public ResponseCookie issue(String refreshToken, boolean persistent) {
        ResponseCookie.ResponseCookieBuilder builder = base(refreshToken);
        if (persistent) {
            builder.maxAge(jwtProperties.refreshTokenValidity());
        }
        return builder.build();
    }

    // 브라우저에서 지운다. 이름·Path가 같아야 같은 쿠키로 인식된다
    public ResponseCookie expire() {
        return base("").maxAge(0).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(cookieProperties.secure())
                .sameSite(SAME_SITE)
                .path(PATH);
    }
}
