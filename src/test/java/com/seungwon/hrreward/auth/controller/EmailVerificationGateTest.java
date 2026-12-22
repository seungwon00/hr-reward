package com.seungwon.hrreward.auth.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.auth.AccountApiTestSupport;
import com.seungwon.hrreward.auth.AuthRequests;
import com.seungwon.hrreward.global.auth.JwtProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 이메일 인증 전 사용자는 내 정보·인증 코드·인증 API만 쓰고, 그 밖의 API는 403 A008
class EmailVerificationGateTest extends AccountApiTestSupport {

    private static final String EMAIL = "user@test.com";
    private static final String STORE_JSON = "{\"name\":\"매장\"}";

    @Autowired
    private JwtProperties jwtProperties;

    @Test
    void unverifiedUserCanUseAllowedApis() throws Exception {
        signUpOk(EMAIL);
        MvcResult login = mockMvc.perform(AuthRequests.login(EMAIL, PASSWORD)).andExpect(status().isOk()).andReturn();
        String token = accessTokenOf(login);

        getAs(token, "/api/v1/users/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.emailVerified").value(false));
        // 가입 때 보낸 코드의 재발송 대기 시간이라 429지만, 인증 여부로 막히지는 않는다
        assertNotBlockedByVerification(postAs(token, "/api/v1/auth/email-verification/send", ""));
        postAs(token, "/api/v1/auth/email-verification/verify", "{\"code\":\"000000\"}")
                .andExpect(jsonPath("$.code").value("A006"));
        mockMvc.perform(get("/api/v1/terms")).andExpect(status().isOk());
        mockMvc.perform(AuthRequests.reissue(AuthRequests.refreshToken(login))).andExpect(status().isOk());
        mockMvc.perform(AuthRequests.withCsrfHeader(post("/api/v1/auth/logout-all"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void unverifiedUserIsRejectedFromOtherApis() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);

        expectNotVerified(getAs(token, "/api/v1/me/stores"));
        expectNotVerified(postAs(token, "/api/v1/stores", STORE_JSON));
        expectNotVerified(postAs(token, "/api/v1/stores/join", "{\"code\":\"ABCDEFGH\"}"));
        expectNotVerified(getAs(token, "/api/v1/me/former-stores"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM stores", Integer.class)).isZero();
    }

    @Test
    void tokenReissuedAfterVerificationIsAllowed() throws Exception {
        signUpOk(EMAIL);
        MvcResult login = mockMvc.perform(AuthRequests.login(EMAIL, PASSWORD)).andExpect(status().isOk()).andReturn();
        String token = accessTokenOf(login);

        postAs(token, "/api/v1/auth/email-verification/verify",
                "{\"code\":\"" + emailSender.lastVerificationCode(EMAIL) + "\"}").andExpect(status().isNoContent());
        // 인증 전에 받은 토큰에는 미인증이 담겨 있다: 재발급해야 풀린다
        expectNotVerified(getAs(token, "/api/v1/me/stores"));

        String reissued = accessTokenOf(mockMvc.perform(AuthRequests.reissue(AuthRequests.refreshToken(login)))
                .andExpect(status().isOk()).andReturn());
        getAs(reissued, "/api/v1/me/stores").andExpect(status().isOk());
        postAs(reissued, "/api/v1/stores", STORE_JSON).andExpect(status().isCreated());
    }

    @Test
    void verifiedUserLoginTokenIsAllowed() throws Exception {
        signUpOk(EMAIL);
        verifyByDb(EMAIL);

        postAs(accessToken(EMAIL), "/api/v1/stores", STORE_JSON).andExpect(status().isCreated());
    }

    @Test
    void legacyTokenWithoutClaimIsRejectedUntilReissueReadsVerifiedFromDb() throws Exception {
        Long userId = signUpOk(EMAIL);
        MvcResult login = mockMvc.perform(AuthRequests.login(EMAIL, PASSWORD)).andExpect(status().isOk()).andReturn();
        // 로그인한 뒤에 인증됨: 재발급이 토큰을 만들 때 DB를 다시 읽어야 ev=true가 된다
        verifyByDb(EMAIL);
        String legacy = legacyToken(userId);

        getAs(legacy, "/api/v1/users/me").andExpect(status().isOk());
        expectNotVerified(getAs(legacy, "/api/v1/me/stores"));

        String reissued = accessTokenOf(mockMvc.perform(AuthRequests.reissue(AuthRequests.refreshToken(login)))
                .andExpect(status().isOk()).andReturn());
        assertThat(emailVerifiedClaim(reissued)).isTrue();
        getAs(reissued, "/api/v1/me/stores").andExpect(status().isOk());
    }

    @Test
    void unverifiedUserIsStillRejectedAfterReissue() throws Exception {
        Long userId = signUpOk(EMAIL);
        MvcResult login = mockMvc.perform(AuthRequests.login(EMAIL, PASSWORD)).andExpect(status().isOk()).andReturn();
        expectNotVerified(getAs(legacyToken(userId), "/api/v1/me/stores"));

        String reissued = accessTokenOf(mockMvc.perform(AuthRequests.reissue(AuthRequests.refreshToken(login)))
                .andExpect(status().isOk()).andReturn());
        assertThat(emailVerifiedClaim(reissued)).isFalse();
        expectNotVerified(getAs(reissued, "/api/v1/me/stores"));
    }

    // 이메일 인증 여부(ev) 클레임 도입 전 형식의 액세스 토큰
    private String legacyToken(Long userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("gen", 0)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(jwtProperties.accessTokenValidity())))
                .signWith(signingKey())
                .compact();
    }

    private Boolean emailVerifiedClaim(String accessToken) {
        return Jwts.parser().verifyWith(signingKey()).build()
                .parseSignedClaims(accessToken).getPayload().get("ev", Boolean.class);
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtProperties.secret()));
    }

    private void verifyByDb(String email) {
        jdbcTemplate.update("UPDATE users SET email_verified_at = NOW() WHERE email = ?", email);
    }

    private static String accessTokenOf(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private static void expectNotVerified(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("A008"));
    }

    private static void assertNotBlockedByVerification(ResultActions result) throws Exception {
        assertThat(result.andReturn().getResponse().getStatus()).isNotEqualTo(403);
    }
}
