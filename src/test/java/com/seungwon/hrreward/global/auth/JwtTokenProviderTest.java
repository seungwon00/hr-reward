package com.seungwon.hrreward.global.auth;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    private static final String SECRET = "aHItcmV3YXJkLXRlc3Qtb25seS1qd3Qtc2VjcmV0LW5vdC1mb3ItcHJvZHVjdGlvbg==";
    private static final String OTHER_SECRET = "YW5vdGhlci10ZXN0LW9ubHktand0LXNlY3JldC1mb3ItZm9yZ2VyeS1jaGVja3MhIQ==";
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private final JwtTokenProvider provider = providerAt(SECRET, NOW);

    @Test
    void createdTokenContainsOnlyUserIdSessionGenerationAndEmailVerified() {
        String token = provider.createAccessToken(42L, 3L, true);

        assertThat(provider.parse(token)).isEqualTo(new JwtTokenProvider.AccessToken(42L, 3L, true));

        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
        assertThat(payload).isEqualTo("{\"sub\":\"42\",\"gen\":3,\"ev\":true,\"iat\":1767225600,\"exp\":1767227400}");
    }

    @Test
    void unverifiedClaimRoundTrips() {
        String token = provider.createAccessToken(42L, 3L, false);

        assertThat(provider.parse(token).emailVerified()).isFalse();
    }

    @Test
    void tokenWithoutClaimsIsGenerationZeroAndUnverified() {
        // 세대·이메일 인증 여부 도입 전에 발급된 토큰 형식 (gen·ev 클레임 없음)
        String legacy = Jwts.builder()
                .subject("42")
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(Duration.ofMinutes(30))))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)))
                .compact();

        assertThat(provider.parse(legacy)).isEqualTo(new JwtTokenProvider.AccessToken(42L, 0L, false));
    }

    @Test
    void tokenIsValidUntilExpiration() {
        String token = provider.createAccessToken(1L, 0L, true);

        assertThat(providerAt(SECRET, NOW.plus(Duration.ofMinutes(29))).getUserId(token)).isEqualTo(1L);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = provider.createAccessToken(1L, 0L, true);
        JwtTokenProvider later = providerAt(SECRET, NOW.plus(Duration.ofMinutes(31)));

        assertThatThrownBy(() -> later.getUserId(token))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.EXPIRED_TOKEN);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String forged = providerAt(OTHER_SECRET, NOW).createAccessToken(1L, 0L, true);

        assertThatThrownBy(() -> provider.getUserId(forged))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void malformedTokenIsRejected() {
        assertThatThrownBy(() -> provider.getUserId("not-a-jwt"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void unsignedTokenIsRejected() {
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes());
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"sub\":\"1\"}".getBytes());

        assertThatThrownBy(() -> provider.getUserId(header + "." + payload + "."))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_TOKEN);
    }

    @Test
    void secretShorterThan256BitsIsRejectedAtStartup() {
        String shortSecret = Base64.getEncoder().encodeToString("too-short-secret".getBytes());

        assertThatThrownBy(() -> providerAt(shortSecret, NOW))
                .isInstanceOf(WeakKeyException.class);
    }

    private static JwtTokenProvider providerAt(String secret, Instant now) {
        JwtProperties properties = new JwtProperties(secret, Duration.ofMinutes(30), Duration.ofDays(14), Duration.ofDays(1));
        return new JwtTokenProvider(properties, Clock.fixed(now, ZoneOffset.UTC));
    }
}
