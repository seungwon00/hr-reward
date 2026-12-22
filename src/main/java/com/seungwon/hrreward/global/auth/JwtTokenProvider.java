package com.seungwon.hrreward.global.auth;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

// Access Token(JWT) 발급·검증. 클레임은 sub(userId), gen(세션 세대), ev(이메일 인증 여부), iat, exp.
// gen이 없는 토큰(세대 도입 전에 발급)은 세대 0으로, ev가 없는 토큰은 미인증으로 본다
// (인증된 사용자는 403 A008을 받으면 웹이 재발급해 ev가 담긴 토큰으로 다시 보낸다).
@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final Duration accessTokenValidity;
    private final Clock clock;
    private final JwtParser parser;

    @Autowired
    public JwtTokenProvider(JwtProperties properties) {
        this(properties, Clock.systemUTC());
    }

    // 만료 테스트용으로 시계를 주입할 수 있게 열어 둠
    JwtTokenProvider(JwtProperties properties, Clock clock) {
        // 32바이트 미만이면 jjwt가 WeakKeyException을 던져 기동이 실패한다
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secret()));
        this.accessTokenValidity = properties.accessTokenValidity();
        this.clock = clock;
        this.parser = Jwts.parser()
                .verifyWith(key)
                .clock(() -> Date.from(clock.instant()))
                .build();
    }

    static final String GENERATION_CLAIM = "gen";
    static final String EMAIL_VERIFIED_CLAIM = "ev";

    /** 검증된 액세스 토큰의 내용 */
    public record AccessToken(Long userId, long generation, boolean emailVerified) {
    }

    // 이메일 인증 여부는 발급 시점의 값이다. 인증을 마치면 재발급해야 새 값이 담긴다
    public String createAccessToken(Long userId, long generation, boolean emailVerified) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(GENERATION_CLAIM, generation)
                .claim(EMAIL_VERIFIED_CLAIM, emailVerified)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenValidity)))
                .signWith(key)
                .compact();
    }

    public Long getUserId(String accessToken) {
        return parse(accessToken).userId();
    }

    // 서명·만료를 확인하고 내용을 꺼낸다. 세대가 현재와 같은지는 호출한 쪽(JwtAuthenticationFilter)이 확인한다
    public AccessToken parse(String accessToken) {
        try {
            Claims claims = parser.parseSignedClaims(accessToken).getPayload();
            Number generation = claims.get(GENERATION_CLAIM, Number.class);
            Boolean emailVerified = claims.get(EMAIL_VERIFIED_CLAIM, Boolean.class);
            return new AccessToken(Long.valueOf(claims.getSubject()), generation == null ? 0 : generation.longValue(),
                    Boolean.TRUE.equals(emailVerified));
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.EXPIRED_TOKEN);
        } catch (JwtException | IllegalArgumentException e) {
            // 서명 불일치, 형식 오류, sub 누락·숫자 아님
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
    }

    public Duration getAccessTokenValidity() {
        return accessTokenValidity;
    }
}
