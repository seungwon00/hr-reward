package com.seungwon.hrreward.auth.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.mail.MailMessage;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PasswordResetControllerTest {

    private static final String EMAIL = "user@test.com";
    private static final String OLD_PASSWORD = "password123!";
    private static final String NEW_PASSWORD = "newPassword456!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private RecordingEmailSender emailSender;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() throws Exception {
        signUp(EMAIL);
        emailSender.clear(); // 가입 때 나간 인증 코드 메일은 이 테스트의 관심 밖
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM user_terms_agreements");
        userRepository.deleteAll();
        redisTemplate.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
        emailSender.clear();
    }

    // ---------- 요청 ----------

    @Test
    void requestSendsResetLinkAndStoresOnlyTokenHash() throws Exception {
        requestReset(EMAIL).andExpect(status().isAccepted()).andExpect(content().string(""));

        List<MailMessage> mails = emailSender.sentTo(EMAIL);
        assertThat(mails).hasSize(1);
        assertThat(mails.getFirst().subject()).isEqualTo("[HR Reward] 비밀번호 재설정 안내");
        assertThat(mails.getFirst().html()).contains("http://localhost:5173/reset-password#token=");

        String token = emailSender.lastResetToken(EMAIL);
        Long userId = userId(EMAIL);
        assertThat(redisTemplate.hasKey("auth:pwreset:" + token)).isFalse();
        String tokenKey = "auth:pwreset:" + SecureTokens.sha256(token);
        assertThat(redisTemplate.opsForValue().get(tokenKey)).isEqualTo(String.valueOf(userId));
        assertThat(redisTemplate.getExpire(tokenKey)).isBetween(29L * 60, 30L * 60);
    }

    @Test
    void requestForUnknownOrWithdrawnAccountLooksTheSameButSendsNothing() throws Exception {
        signUp("withdrawn@test.com");
        User withdrawn = userRepository.findByEmail("withdrawn@test.com").orElseThrow();
        withdrawn.withdraw();
        userRepository.save(withdrawn);
        emailSender.clear();

        MvcResult existing = requestReset(EMAIL).andReturn();
        MvcResult unknown = requestReset("none@test.com").andReturn();
        MvcResult withdrawnResult = requestReset("withdrawn@test.com").andReturn();

        for (MvcResult result : List.of(unknown, withdrawnResult)) {
            assertThat(result.getResponse().getStatus()).isEqualTo(existing.getResponse().getStatus()).isEqualTo(202);
            assertThat(result.getResponse().getContentAsString()).isEqualTo(existing.getResponse().getContentAsString());
        }
        assertThat(emailSender.sent()).extracting(MailMessage::to).containsExactly(EMAIL);
        assertThat(redisTemplate.keys("auth:pwreset:*")).hasSize(2); // 토큰 키 + 사용자 포인터 (EMAIL 것만)
    }

    @Test
    void newRequestInvalidatesPreviousToken() throws Exception {
        requestReset(EMAIL);
        String first = emailSender.lastResetToken(EMAIL);
        requestReset(EMAIL);
        String second = emailSender.lastResetToken(EMAIL);

        confirm(first, NEW_PASSWORD).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A004"));
        confirm(second, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void requestValidatesEmail() throws Exception {
        postJson("/api/v1/auth/password-reset/request", "{\"email\":\"not-email\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    @Test
    void requestStillAcceptedWhenMailServerFails() throws Exception {
        emailSender.failing(true);

        requestReset(EMAIL).andExpect(status().isAccepted());
    }

    // ---------- 확인 ----------

    @Test
    void confirmChangesPasswordAndLogsOutEveryDevice() throws Exception {
        signUp("other@test.com");
        String phone = refreshToken(login(EMAIL, OLD_PASSWORD));
        String laptop = refreshToken(login(EMAIL, OLD_PASSWORD));
        String otherUser = refreshToken(login("other@test.com", OLD_PASSWORD));
        requestReset(EMAIL);

        confirm(emailSender.lastResetToken(EMAIL), NEW_PASSWORD).andExpect(status().isNoContent());

        login(EMAIL, OLD_PASSWORD).andExpect(status().isUnauthorized());
        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
        reissue(phone).andExpect(status().isUnauthorized());
        reissue(laptop).andExpect(status().isUnauthorized());
        reissue(otherUser).andExpect(status().isOk());
        assertThat(redisTemplate.keys("auth:pwreset:*")).isEmpty();

        List<MailMessage> mails = emailSender.sentTo(EMAIL);
        assertThat(mails.getLast().subject()).isEqualTo("[HR Reward] 비밀번호가 변경되었어요");
    }

    @Test
    void confirmMarksUnverifiedEmailAsVerified() throws Exception {
        assertThat(userRepository.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isFalse();
        requestReset(EMAIL);

        confirm(emailSender.lastResetToken(EMAIL), NEW_PASSWORD).andExpect(status().isNoContent());

        assertThat(userRepository.findByEmail(EMAIL).orElseThrow().isEmailVerified()).isTrue();
    }

    @Test
    void confirmKeepsExistingVerificationTime() throws Exception {
        jdbcTemplate.update("UPDATE users SET email_verified_at = '2026-01-02 03:04:05' WHERE email = ?", EMAIL);
        requestReset(EMAIL);

        confirm(emailSender.lastResetToken(EMAIL), NEW_PASSWORD).andExpect(status().isNoContent());

        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM users WHERE email = ?",
                LocalDateTime.class, EMAIL)).isEqualTo(LocalDateTime.of(2026, 1, 2, 3, 4, 5));
    }

    @Test
    void tokenCanBeUsedOnlyOnce() throws Exception {
        requestReset(EMAIL);
        String token = emailSender.lastResetToken(EMAIL);

        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
        confirm(token, "anotherPassword789!")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("A004"));
        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void concurrentConfirmWithSameTokenSucceedsOnce() throws Exception {
        requestReset(EMAIL);
        String token = emailSender.lastResetToken(EMAIL);

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            tasks.add(() -> confirm(token, NEW_PASSWORD).andReturn().getResponse().getStatus());
        }
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(5)) {
            for (Future<Integer> future : executor.invokeAll(tasks)) {
                statuses.add(future.get());
            }
        }

        assertThat(statuses).containsOnlyOnce(204).filteredOn(s -> s != 204).containsOnly(400);
    }

    @Test
    void invalidPasswordDoesNotConsumeToken() throws Exception {
        requestReset(EMAIL);
        String token = emailSender.lastResetToken(EMAIL);

        confirm(token, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void unknownTokenIsRejected() throws Exception {
        confirm("unknown-token", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("A004"));
    }

    @Test
    void confirmSucceedsEvenWhenNotificationMailFails() throws Exception {
        requestReset(EMAIL);
        String token = emailSender.lastResetToken(EMAIL);
        emailSender.failing(true);

        confirm(token, NEW_PASSWORD).andExpect(status().isNoContent());
        login(EMAIL, NEW_PASSWORD).andExpect(status().isOk());
    }

    // ---------- 요청 횟수 제한 ----------

    @Test
    void requestIsLimitedPerEmail() throws Exception {
        for (int i = 0; i < 3; i++) {
            requestReset(EMAIL).andExpect(status().isAccepted());
        }

        requestReset(EMAIL)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"))
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        // 없는 이메일도 똑같이 제한된다 (제한 여부로 가입 여부를 알 수 없음)
        for (int i = 0; i < 3; i++) {
            requestReset("none@test.com").andExpect(status().isAccepted());
        }
        requestReset("none@test.com").andExpect(status().isTooManyRequests());
        assertThat(emailSender.sentTo(EMAIL)).hasSize(3);
    }

    @Test
    void requestIsLimitedPerIp() throws Exception {
        for (int i = 0; i < 20; i++) {
            requestReset("user" + i + "@test.com").andExpect(status().isAccepted());
        }

        requestReset("user20@test.com").andExpect(status().isTooManyRequests());
        // 다른 IP는 영향 없음
        mockMvc.perform(post("/api/v1/auth/password-reset/request")
                        .with(request -> {
                            request.setRemoteAddr("203.0.113.7");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user20@test.com\"}"))
                .andExpect(status().isAccepted());
    }

    @Test
    void confirmIsLimitedPerIp() throws Exception {
        for (int i = 0; i < 20; i++) {
            confirm("unknown-token", NEW_PASSWORD).andExpect(status().isBadRequest());
        }

        confirm("unknown-token", NEW_PASSWORD).andExpect(status().isTooManyRequests());
    }

    // ---------- helpers ----------

    private void signUp(String email) throws Exception {
        postJson("/api/v1/auth/signup", """
                {"email":"%s","password":"%s","name":"홍길동","phone":"01012345678",
                 "agreedTerms":[{"type":"SERVICE","version":"2026-12-01"},{"type":"PRIVACY","version":"2026-12-01"}]}
                """.formatted(email, OLD_PASSWORD))
                .andExpect(status().isCreated());
    }

    private Long userId(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    private ResultActions requestReset(String email) throws Exception {
        return postJson("/api/v1/auth/password-reset/request", "{\"email\":\"" + email + "\"}");
    }

    private ResultActions confirm(String token, String newPassword) throws Exception {
        return postJson("/api/v1/auth/password-reset/confirm",
                "{\"token\":\"" + token + "\",\"newPassword\":\"" + newPassword + "\"}");
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private ResultActions reissue(String refreshToken) throws Exception {
        return postJson("/api/v1/auth/reissue", "{\"refreshToken\":\"" + refreshToken + "\"}");
    }

    private static String refreshToken(ResultActions login) throws Exception {
        return JsonPath.read(login.andReturn().getResponse().getContentAsString(), "$.refreshToken");
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
