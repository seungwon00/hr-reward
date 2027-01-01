package com.seungwon.hrreward.auth.controller;

import com.seungwon.hrreward.auth.AuthRequests;
import com.seungwon.hrreward.auth.repository.RefreshTokenRepository;
import com.seungwon.hrreward.global.auth.JwtProperties;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.store.StoreApiTestSupport;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학생 계정 도입 전에 발급된 토큰 (감사 문서 4.1·6.2): 액세스 토큰에 at이 없으면 STANDARD.
// 리프레시 토큰은 클레임 없는 불투명 값이라 재발급 때 DB의 계정 종류를 담는다
class LegacyTokenCompatTest extends StoreApiTestSupport {

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void verifiedTokenWithoutAccountTypeIsAStandardAccount() throws Exception {
        Long user = createUser();
        String legacy = sign(Jwts.builder().subject(String.valueOf(user)).claim("gen", 0).claim("ev", true));

        withToken(legacy, "/api/v1/me/stores").andExpect(status().isOk());
        withToken(legacy, "/api/v1/users/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("STANDARD"));
        withToken(legacy, "/api/v1/me/student")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
    }

    @Test
    void tokenWithoutEmailVerifiedOrAccountTypeIsStillUnverified() throws Exception {
        Long user = createUser();
        String legacy = sign(Jwts.builder().subject(String.valueOf(user)));

        withToken(legacy, "/api/v1/me/stores")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A008"));
    }

    @Test
    void unknownAccountTypeIsAnInvalidToken() throws Exception {
        Long user = createUser();
        String token = sign(Jwts.builder().subject(String.valueOf(user)).claim("ev", true).claim("at", "ADMIN"));

        withToken(token, "/api/v1/users/me")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A002"));
    }

    @Test
    void refreshTokenIssuedBeforeStudentAccountsReissuesAStandardToken() throws Exception {
        Long user = createUser();

        String body = mockMvc.perform(AuthRequests.reissue(storedRefreshToken(user)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(TokenPayloads.of(body)).contains("\"at\":\"STANDARD\"").contains("\"ev\":true");
    }

    @Test
    void studentAccountRefreshTokenReissuesAStudentToken() throws Exception {
        Long child = createChildUser(ChildOrigin.GUARDIAN);

        String body = mockMvc.perform(AuthRequests.reissue(storedRefreshToken(child)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(TokenPayloads.of(body)).contains("\"at\":\"CHILD\"").contains("\"ev\":false");
    }

    // 로그인 때 저장하는 형식 그대로 (학생 계정 도입 전후로 바뀌지 않았다)
    private String storedRefreshToken(Long userId) {
        String raw = SecureTokens.generate();
        refreshTokenRepository.save(SecureTokens.sha256(raw), userId, 0L, false, Duration.ofDays(1));
        return raw;
    }

    private String sign(JwtBuilder builder) {
        Instant now = Instant.now();
        return builder.issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofMinutes(30))))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtProperties.secret())))
                .compact();
    }

    private ResultActions withToken(String accessToken, String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }
}
