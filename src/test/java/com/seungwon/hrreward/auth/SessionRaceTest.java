package com.seungwon.hrreward.auth;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.auth.repository.RefreshTokenRepository;
import com.seungwon.hrreward.global.auth.JwtTokenProvider;
import com.seungwon.hrreward.global.mail.RecordingEmailSender;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 이슈 #39: 재발급(기존 토큰 소비 → 새 토큰 저장) 도중에 비밀번호 재설정의 전체 로그아웃이 끼어드는 경쟁 상황.
 * 재발급 스레드를 "기존 토큰을 소비한 뒤, 액세스 토큰을 만들기 직전"에 멈춰 두고 그 사이에 비밀번호를 바꾼 다음 풀어 준다.
 * 비밀번호를 바꾼 뒤에는 그 재발급으로 나온 리프레시·액세스 토큰이 모두 쓸 수 없어야 한다
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SessionRaceTest {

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
    private RecordingEmailSender emailSender;

    @MockitoSpyBean
    private JwtTokenProvider jwtTokenProvider;

    @MockitoSpyBean
    private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void setUp() {
        flushRedis();
        emailSender.clear();
        userRepository.save(User.create(EMAIL, passwordEncoder.encode(PASSWORD), "홍길동", "01012345678"));
    }

    @AfterEach
    void tearDown() {
        reset(jwtTokenProvider, refreshTokenRepository);
        jdbcTemplate.update("DELETE FROM user_terms_agreements");
        userRepository.deleteAll();
        flushRedis();
        emailSender.clear();
    }

    @Test
    void tokensReissuedWhilePasswordChangesDoNotSurvive() throws Exception {
        String refreshToken = JsonPath.read(login().andReturn().getResponse().getContentAsString(), "$.refreshToken");
        postJson("/api/v1/auth/password-reset/request", "{\"email\":\"" + EMAIL + "\"}").andExpect(status().isAccepted());
        String resetToken = emailSender.lastResetToken(EMAIL);

        CountDownLatch paused = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        doAnswer(invocation -> {
            if (first.getAndSet(false)) {
                paused.countDown();
                assertThat(resume.await(10, TimeUnit.SECONDS)).isTrue();
            }
            return invocation.callRealMethod();
        }).when(jwtTokenProvider).createAccessToken(anyLong(), anyLong());

        String reissued;
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<String> reissue = executor.submit(() ->
                    reissue(refreshToken).andReturn().getResponse().getContentAsString());
            assertThat(paused.await(10, TimeUnit.SECONDS)).isTrue();

            // 재발급이 멈춰 있는 사이 비밀번호 변경 (전체 로그아웃)
            postJson("/api/v1/auth/password-reset/confirm",
                    "{\"token\":\"" + resetToken + "\",\"newPassword\":\"newPassword456!\"}")
                    .andExpect(status().isNoContent());
            resume.countDown();
            reissued = reissue.get(10, TimeUnit.SECONDS);
        }

        // 재발급 자체가 거부됐거나, 받은 토큰이 있어도 둘 다 쓸 수 없어야 한다
        if (reissued.contains("refreshToken")) {
            reissue(JsonPath.read(reissued, "$.refreshToken")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/v1/users/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.read(reissued, "$.accessToken")))
                    .andExpect(status().isUnauthorized());
        }
    }

    /**
     * 고친 뒤 생긴 지점: 재발급이 세대 캐시를 확인한 뒤, 원자 회전(Lua) 직전에 비밀번호가 바뀌는 경우.
     * 회전 안에서 세대를 다시 비교하므로 새 토큰이 만들어지지 않는다
     */
    @Test
    void passwordChangeJustBeforeRotationRejectsTheReissue() throws Exception {
        String refreshToken = JsonPath.read(login().andReturn().getResponse().getContentAsString(), "$.refreshToken");
        postJson("/api/v1/auth/password-reset/request", "{\"email\":\"" + EMAIL + "\"}").andExpect(status().isAccepted());
        String resetToken = emailSender.lastResetToken(EMAIL);

        CountDownLatch paused = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        doAnswer(invocation -> {
            paused.countDown();
            assertThat(resume.await(10, TimeUnit.SECONDS)).isTrue();
            return invocation.callRealMethod();
        }).when(refreshTokenRepository).rotate(any(), any(), any());

        int reissueStatus;
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<Integer> reissue = executor.submit(() -> reissue(refreshToken).andReturn().getResponse().getStatus());
            assertThat(paused.await(10, TimeUnit.SECONDS)).isTrue();

            postJson("/api/v1/auth/password-reset/confirm",
                    "{\"token\":\"" + resetToken + "\",\"newPassword\":\"newPassword456!\"}")
                    .andExpect(status().isNoContent());
            resume.countDown();
            reissueStatus = reissue.get(10, TimeUnit.SECONDS);
        }

        assertThat(reissueStatus).isEqualTo(401);
        assertThat(redisTemplate.keys("auth:refresh:*")).isEmpty();
    }

    private ResultActions login() throws Exception {
        return postJson("/api/v1/auth/login", "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isOk());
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
