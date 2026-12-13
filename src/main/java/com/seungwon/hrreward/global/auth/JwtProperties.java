package com.seungwon.hrreward.global.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @param refreshTokenValidity        "로그인 유지" 리프레시 토큰의 유효 기간 (쿠키 Max-Age와 Redis TTL)
 * @param sessionRefreshTokenValidity "로그인 유지"가 아닌 토큰의 서버 쪽 유효 기간. 쿠키는 세션 쿠키지만 브라우저의
 *                                    탭 복원이 세션 쿠키를 되살리므로, 이 기간 동안 쓰지 않으면 서버에서 끝낸다.
 *                                    재발급마다 다시 연장된다
 */
@Validated
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        @NotBlank String secret,
        @NotNull Duration accessTokenValidity,
        @NotNull Duration refreshTokenValidity,
        @NotNull Duration sessionRefreshTokenValidity
) {

    public Duration refreshTokenValidity(boolean persistent) {
        return persistent ? refreshTokenValidity : sessionRefreshTokenValidity;
    }
}
