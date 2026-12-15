package com.seungwon.hrreward.global.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 학원 출석 태블릿의 자격 쿠키 (설계 docs/design/academy.md 4.2).
 * <ul>
 *   <li>HttpOnly: 자바스크립트가 읽을 수 없다 (XSS로 자격을 빼 가 다른 기기에서 쓰지 못하게)</li>
 *   <li>SameSite=Strict, Path=/api/v1/kiosk: 태블릿 API에만 붙는다</li>
 *   <li>Secure는 리프레시 토큰 쿠키와 같은 설정(app.auth.refresh-cookie.secure)을 따른다</li>
 *   <li>1년 유지. 원장이 사용 중지하면 서버에서 바로 무효가 된다 (매 요청 DB 확인)</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class KioskCookies {

    public static final String NAME = "hr_kiosk";
    public static final String PATH = "/api/v1/kiosk";
    private static final Duration MAX_AGE = Duration.ofDays(365);

    private final RefreshCookieProperties cookieProperties;

    public ResponseCookie issue(String token) {
        return ResponseCookie.from(NAME, token)
                .httpOnly(true)
                .secure(cookieProperties.secure())
                .sameSite("Strict")
                .path(PATH)
                .maxAge(MAX_AGE)
                .build();
    }
}
