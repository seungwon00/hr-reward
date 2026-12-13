package com.seungwon.hrreward.auth;

import com.seungwon.hrreward.global.auth.AuthCsrfFilter;
import com.seungwon.hrreward.global.auth.RefreshTokenCookies;
import jakarta.servlet.http.Cookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// 웹처럼 인증 API를 부르는 요청: CSRF 헤더를 붙이고 리프레시 토큰은 쿠키로 주고받는다
public final class AuthRequests {

    private AuthRequests() {
    }

    public static MockHttpServletRequestBuilder login(String email, String password) {
        return login(email, password, false);
    }

    public static MockHttpServletRequestBuilder login(String email, String password, boolean rememberMe) {
        return withCsrfHeader(post("/api/v1/auth/login"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"rememberMe\":%s}".formatted(email, password, rememberMe));
    }

    public static MockHttpServletRequestBuilder reissue(String refreshToken) {
        return withRefreshCookie(withCsrfHeader(post("/api/v1/auth/reissue")), refreshToken);
    }

    public static MockHttpServletRequestBuilder logout(String refreshToken) {
        return withRefreshCookie(withCsrfHeader(post("/api/v1/auth/logout")), refreshToken);
    }

    public static MockHttpServletRequestBuilder withCsrfHeader(MockHttpServletRequestBuilder builder) {
        return builder.header(AuthCsrfFilter.HEADER, "XMLHttpRequest");
    }

    public static MockHttpServletRequestBuilder withRefreshCookie(MockHttpServletRequestBuilder builder, String refreshToken) {
        return refreshToken == null ? builder : builder.cookie(new Cookie(RefreshTokenCookies.NAME, refreshToken));
    }

    /** 응답의 Set-Cookie 헤더 원문 (리프레시 토큰 쿠키) */
    public static String refreshSetCookie(MvcResult result) {
        return result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(header -> header.startsWith(RefreshTokenCookies.NAME + "="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("리프레시 토큰 쿠키가 없습니다"));
    }

    /** 응답 쿠키에 담긴 리프레시 토큰 값 */
    public static String refreshToken(MvcResult result) {
        String header = refreshSetCookie(result);
        return header.substring(RefreshTokenCookies.NAME.length() + 1, header.indexOf(';'));
    }
}
