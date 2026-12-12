package com.seungwon.hrreward.auth;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.auth.repository.SessionGenerationRepository;
import com.seungwon.hrreward.auth.service.SessionService;
import com.seungwon.hrreward.global.auth.JwtProperties;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 세션 세대(이슈 #39): 세대를 올리면 그 사용자의 모든 토큰이 즉시 무효. 원본은 DB, Redis는 캐시
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SessionGenerationTest {

    private static final String EMAIL = "user@test.com";
    private static final String PASSWORD = "password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JwtProperties jwtProperties;

    @MockitoSpyBean
    private SessionGenerationRepository generationRepository;

    private Long userId;

    @BeforeEach
    void setUp() {
        flushRedis();
        userId = userRepository.save(User.create(EMAIL, passwordEncoder.encode(PASSWORD), "홍길동", "01012345678")).getId();
    }

    @AfterEach
    void tearDown() {
        reset(generationRepository);
        jdbcTemplate.update("DELETE FROM user_terms_agreements");
        userRepository.deleteAll();
        flushRedis();
    }

    @Test
    void endingAllSessionsRejectsExistingAccessAndRefreshTokensImmediately() throws Exception {
        String login = login();
        String accessToken = JsonPath.read(login, "$.accessToken");
        String refreshToken = JsonPath.read(login, "$.refreshToken");
        me(accessToken).andExpect(status().isOk());

        endAllSessions();

        me(accessToken).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A011"));
        reissue(refreshToken).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A002"));
        // 새로 로그인하면 새 세대로 정상 사용
        String again = login();
        me(JsonPath.read(again, "$.accessToken")).andExpect(status().isOk());
        reissue(JsonPath.read(again, "$.refreshToken")).andExpect(status().isOk());
        assertThat(dbGeneration()).isEqualTo(1);
        assertThat(redisTemplate.opsForValue().get("auth:gen:" + userId)).isEqualTo("1");
    }

    @Test
    void reissuedTokensKeepTheGeneration() throws Exception {
        endAllSessions(); // 세대 1
        String refreshToken = JsonPath.read(login(), "$.refreshToken");

        String reissued = reissue(refreshToken).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        me(JsonPath.read(reissued, "$.accessToken")).andExpect(status().isOk());
        String newHash = SecureTokens.sha256(JsonPath.read(reissued, "$.refreshToken"));
        assertThat(redisTemplate.opsForValue().get("auth:refresh:" + newHash)).isEqualTo(userId + ":1");
    }

    @Test
    void redisResetFallsBackToDatabaseAndDoesNotReviveOldTokens() throws Exception {
        String oldToken = JsonPath.read(login(), "$.accessToken"); // 세대 0
        endAllSessions();
        String newToken = JsonPath.read(login(), "$.accessToken"); // 세대 1

        flushRedis(); // Redis 초기화: 세대 캐시가 사라짐

        me(oldToken).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A011"));
        me(newToken).andExpect(status().isOk());
        assertThat(redisTemplate.opsForValue().get("auth:gen:" + userId)).isEqualTo("1"); // DB에서 다시 채움
    }

    @Test
    void tokensWithoutGenerationAreTreatedAsGenerationZero() throws Exception {
        // 세대 도입 전에 발급된 형식: 액세스 토큰에 gen 클레임 없음, 리프레시 값은 userId만
        String legacyAccess = legacyAccessToken(userId);
        String legacyRefresh = SecureTokens.generate();
        redisTemplate.opsForValue().set("auth:refresh:" + SecureTokens.sha256(legacyRefresh), String.valueOf(userId),
                Duration.ofDays(1));

        me(legacyAccess).andExpect(status().isOk());
        String reissued = reissue(legacyRefresh).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String anotherLegacyRefresh = SecureTokens.generate();
        redisTemplate.opsForValue().set("auth:refresh:" + SecureTokens.sha256(anotherLegacyRefresh),
                String.valueOf(userId), Duration.ofDays(1));

        endAllSessions();

        me(legacyAccess).andExpect(status().isUnauthorized());
        me(JsonPath.read(reissued, "$.accessToken")).andExpect(status().isUnauthorized());
        // 전체 삭제 목록(사용자 Set)에 없던 옛 토큰이 남아 있어도 세대가 달라 재발급 불가
        reissue(anotherLegacyRefresh).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenWithStaleGenerationIsRejectedAndConsumed() throws Exception {
        endAllSessions(); // 세대 1
        String stale = SecureTokens.generate();
        String staleKey = "auth:refresh:" + SecureTokens.sha256(stale);
        redisTemplate.opsForValue().set(staleKey, userId + ":0", Duration.ofDays(1));

        reissue(stale).andExpect(status().isUnauthorized());

        assertThat(redisTemplate.hasKey(staleKey)).isFalse();
        assertThat(redisTemplate.keys("auth:refresh:*")).isEmpty(); // 새 토큰을 만들지 않음
    }

    @Test
    void newGenerationIsAheadOfBothDatabaseAndCache() {
        // 이전 커밋 실패 등으로 Redis 세대가 DB보다 앞서 있는 상황
        redisTemplate.opsForValue().set("auth:gen:" + userId, "5");

        endAllSessions();

        assertThat(dbGeneration()).isEqualTo(6);
        assertThat(redisTemplate.opsForValue().get("auth:gen:" + userId)).isEqualTo("6");
    }

    @Test
    void cacheFillNeverOverwritesAndRaiseNeverLowers() {
        generationRepository.raiseTo(userId, 3);
        generationRepository.fillIfAbsent(userId, 2); // DB에서 읽은 옛 값이 늦게 도착
        generationRepository.raiseTo(userId, 1);      // 순서가 뒤바뀐 올리기

        assertThat(generationRepository.find(userId)).contains(3L);
    }

    @Test
    void rollbackLeavesOnlyTheLogoutEffect() throws Exception {
        String accessToken = JsonPath.read(login(), "$.accessToken");

        transactionTemplate.executeWithoutResult(status -> {
            sessionService.endAllSessions(userId);
            status.setRollbackOnly();
        });

        // DB는 그대로(0)지만 Redis가 앞서(1) 있어 기존 토큰은 무효 = 로그아웃만 된 상태
        assertThat(dbGeneration()).isZero();
        me(accessToken).andExpect(status().isUnauthorized());
        me(JsonPath.read(login(), "$.accessToken")).andExpect(status().isOk());
    }

    @Test
    void redisFailureRejectsAuthenticatedRequestsWith503() throws Exception {
        String accessToken = JsonPath.read(login(), "$.accessToken");
        doThrow(new RedisConnectionFailureException("down (test)")).when(generationRepository).find(anyLong());

        me(accessToken)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("C009"));
        // 인증이 필요 없는 경로는 그대로 (토큰은 무시)
        mockMvc.perform(get("/api/v1/terms").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());
    }

    @Test
    void deletedUserTokenIsRejected() throws Exception {
        String accessToken = JsonPath.read(login(), "$.accessToken");
        userRepository.deleteAll();
        flushRedis();

        me(accessToken).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A002"));
    }

    // ---------- helpers ----------

    private void endAllSessions() {
        transactionTemplate.executeWithoutResult(status -> sessionService.endAllSessions(userId));
    }

    private long dbGeneration() {
        return jdbcTemplate.queryForObject("SELECT session_generation FROM users WHERE id = ?", Long.class, userId);
    }

    private String legacyAccessToken(Long id) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(id))
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofMinutes(30))))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtProperties.secret())))
                .compact();
    }

    private String login() throws Exception {
        return postJson("/api/v1/auth/login", "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions me(String accessToken) throws Exception {
        return mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }

    private ResultActions reissue(String refreshToken) throws Exception {
        return postJson("/api/v1/auth/reissue", "{\"refreshToken\":\"" + refreshToken + "\"}");
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void flushRedis() {
        redisTemplate.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
    }
}
