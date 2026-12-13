package com.seungwon.hrreward.auth.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static com.seungwon.hrreward.auth.AuthRequests.login;
import static com.seungwon.hrreward.auth.AuthRequests.logout;
import static com.seungwon.hrreward.auth.AuthRequests.refreshSetCookie;
import static com.seungwon.hrreward.auth.AuthRequests.refreshToken;
import static com.seungwon.hrreward.auth.AuthRequests.reissue;
import static com.seungwon.hrreward.auth.AuthRequests.withCsrfHeader;
import static com.seungwon.hrreward.auth.AuthRequests.withRefreshCookie;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthControllerTest {

    private static final String SIGN_UP_BODY = """
            {"email":"user@test.com","password":"password123!","name":"홍길동","phone":"01012345678",
             "agreedTerms":[{"type":"SERVICE","version":"2026-12-01"},{"type":"PRIVACY","version":"2026-12-01"}]}
            """;
    private static final String EMAIL = "user@test.com";
    private static final String PASSWORD = "password123!";
    private static final String LOGIN_BODY = """
            {"email":"user@test.com","password":"password123!"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM user_terms_agreements");
        userRepository.deleteAll();
        redisTemplate.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
    }

    @Test
    void healthCheckIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void signUpReturnsCreatedUserId() throws Exception {
        postJson("/api/v1/auth/signup", SIGN_UP_BODY)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").isNumber());
    }

    @Test
    void signUpWithDuplicateEmailReturnsConflict() throws Exception {
        postJson("/api/v1/auth/signup", SIGN_UP_BODY);

        postJson("/api/v1/auth/signup", SIGN_UP_BODY)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("U002"));
    }

    @Test
    void signUpWithInvalidInputReturnsFieldErrors() throws Exception {
        postJson("/api/v1/auth/signup", """
                {"email":"not-email","password":"short","name":"","phone":"010-1234-5678","agreedTerms":[]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors.length()").value(4));
    }

    @Test
    void loginSendsRefreshTokenOnlyAsHttpOnlyCookie() throws Exception {
        signUp();

        MvcResult result = mockMvc.perform(login(EMAIL, PASSWORD, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessTokenExpiresIn").value(1800))
                .andReturn();

        String cookie = refreshSetCookie(result);
        assertThat(cookie)
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=1209600")
                .doesNotContainIgnoringCase("Domain=");
        assertThat(redisTtl(refreshToken(result))).isGreaterThan(Duration.ofDays(13));
    }

    @Test
    void loginWithoutRememberMeIssuesSessionCookieAndShortServerTtl() throws Exception {
        signUp();

        MvcResult result = mockMvc.perform(login(EMAIL, PASSWORD, false)).andExpect(status().isOk()).andReturn();

        assertThat(refreshSetCookie(result)).contains("HttpOnly", "Secure", "SameSite=Strict")
                .doesNotContain("Max-Age").doesNotContain("Expires");
        assertThat(redisTtl(refreshToken(result))).isBetween(Duration.ofHours(23), Duration.ofDays(1));
    }

    @Test
    void reissueKeepsRememberMeKind() throws Exception {
        signUp();
        String persistent = refreshToken(mockMvc.perform(login(EMAIL, PASSWORD, true)).andReturn());
        String session = refreshToken(mockMvc.perform(login(EMAIL, PASSWORD, false)).andReturn());

        assertThat(refreshSetCookie(mockMvc.perform(reissue(persistent)).andExpect(status().isOk()).andReturn()))
                .contains("Max-Age=1209600");
        MvcResult sessionReissued = mockMvc.perform(reissue(session)).andExpect(status().isOk()).andReturn();
        assertThat(refreshSetCookie(sessionReissued)).doesNotContain("Max-Age");
        assertThat(redisTtl(refreshToken(sessionReissued))).isLessThanOrEqualTo(Duration.ofDays(1));
    }

    @Test
    void reissueIgnoresTokenInBody() throws Exception {
        signUp();
        String refreshToken = refreshToken(mockMvc.perform(login(EMAIL, PASSWORD)).andReturn());

        mockMvc.perform(withCsrfHeader(post("/api/v1/auth/reissue"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refreshToken + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A002"));
    }

    @Test
    void loginWithWrongPasswordReturnsUnauthorized() throws Exception {
        signUp();

        mockMvc.perform(login(EMAIL, "wrong-password"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A001"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/auth/login", "/api/v1/auth/reissue", "/api/v1/auth/logout", "/api/v1/auth/logout-all"})
    void cookieEndpointsRequireCsrfHeader(String url) throws Exception {
        mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(LOGIN_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A012"));
    }

    @Test
    void requestWithoutCsrfHeaderDoesNotConsumeToken() throws Exception {
        signUp();
        String refreshToken = refreshToken(mockMvc.perform(login(EMAIL, PASSWORD)).andReturn());

        mockMvc.perform(withRefreshCookie(post("/api/v1/auth/reissue"), refreshToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(withRefreshCookie(post("/api/v1/auth/logout"), refreshToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(reissue(refreshToken)).andExpect(status().isOk());
    }

    @Test
    void reissueWithoutCookieReturnsInvalidToken() throws Exception {
        mockMvc.perform(reissue(null))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A002"));
    }

    @Test
    void publicEndpointIgnoresInvalidAccessToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/signup")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SIGN_UP_BODY))
                .andExpect(status().isCreated());
    }

    @Test
    void protectedEndpointWithoutTokenReturnsUnauthorizedJson() throws Exception {
        mockMvc.perform(withCsrfHeader(post("/api/v1/auth/logout-all")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("C004"));
    }

    @Test
    void protectedEndpointWithInvalidTokenReturnsInvalidToken() throws Exception {
        mockMvc.perform(withCsrfHeader(post("/api/v1/auth/logout-all"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A002"));
    }

    @Test
    void fullFlow_login_reissue_logout() throws Exception {
        signUp();
        String firstRefresh = refreshToken(mockMvc.perform(login(EMAIL, PASSWORD)).andReturn());

        // 재발급: 새 토큰 쌍, 이전 refresh token은 재사용 불가
        MvcResult reissued = mockMvc.perform(reissue(firstRefresh)).andExpect(status().isOk()).andReturn();
        String secondRefresh = refreshToken(reissued);
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);

        mockMvc.perform(reissue(firstRefresh))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A002"));

        // 로그아웃은 액세스 토큰 없이 쿠키만으로. 쿠키를 지우고 서버 토큰도 삭제
        MvcResult loggedOut = mockMvc.perform(logout(secondRefresh)).andExpect(status().isNoContent()).andReturn();
        assertThat(refreshSetCookie(loggedOut)).startsWith("hr_rt=;").contains("Max-Age=0", "Path=/api/v1/auth");
        assertThat(redisTemplate.hasKey("auth:refresh:" + SecureTokens.sha256(secondRefresh))).isFalse();

        mockMvc.perform(reissue(secondRefresh))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A002"));
    }

    @Test
    void logoutIsIdempotentWithoutOrWithUnknownCookie() throws Exception {
        mockMvc.perform(logout(null)).andExpect(status().isNoContent());
        mockMvc.perform(logout("unknown-token")).andExpect(status().isNoContent());
    }

    @Test
    void logoutAllEndsEverySession() throws Exception {
        signUp();
        MvcResult phone = mockMvc.perform(login(EMAIL, PASSWORD, true)).andReturn();
        MvcResult laptop = mockMvc.perform(login(EMAIL, PASSWORD, false)).andReturn();
        String accessToken = JsonPath.read(phone.getResponse().getContentAsString(), "$.accessToken");

        MvcResult result = mockMvc.perform(withCsrfHeader(post("/api/v1/auth/logout-all"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(refreshSetCookie(result)).contains("Max-Age=0");

        mockMvc.perform(reissue(refreshToken(phone))).andExpect(status().isUnauthorized());
        mockMvc.perform(reissue(refreshToken(laptop))).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A011"));
    }

    private void signUp() throws Exception {
        postJson("/api/v1/auth/signup", SIGN_UP_BODY).andExpect(status().isCreated());
    }

    private Duration redisTtl(String refreshToken) {
        Long millis = redisTemplate.getExpire("auth:refresh:" + SecureTokens.sha256(refreshToken), TimeUnit.MILLISECONDS);
        return Duration.ofMillis(millis);
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
