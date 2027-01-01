package com.seungwon.hrreward.auth.controller;

import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.auth.AuthRequests;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.user.domain.ChildOrigin;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 로그인 무작위 대입 제한: 실패만 IP별(50/15분)·식별자+IP별(10/15분)·식별자별(100/1시간)로 센다.
// 식별자는 이메일 또는 학생 계정 로그인 ID이고, trim·소문자로 맞춘 값으로 찾고 센다
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LoginRateLimitTest {

    private static final String EMAIL = "user@test.com";
    private static final String PASSWORD = "password123!";
    private static final String WRONG = "wrong-password";
    private static final String IP = "203.0.113.1";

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

    @BeforeEach
    void setUp() {
        flushRedis();
        userRepository.save(User.create(EMAIL, passwordEncoder.encode(PASSWORD), "홍길동", "01012345678"));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("DELETE FROM user_terms_agreements");
        userRepository.deleteAll();
        flushRedis();
    }

    @Test
    void tenFailuresFromSameIpBlockThatEmailEvenWithCorrectPassword() throws Exception {
        failTimes(EMAIL, IP, 10);

        login(EMAIL, PASSWORD, IP)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, matchesPattern("\\d+")));
        // 같은 계정이라도 다른 IP(진짜 주인)는 영향 없음
        login(EMAIL, PASSWORD, "198.51.100.9").andExpect(status().isOk());
    }

    @Test
    void retryAfterIsTheRemainingWindow() throws Exception {
        failTimes(EMAIL, IP, 10);

        String retryAfter = login(EMAIL, WRONG, IP).andReturn().getResponse().getHeader(HttpHeaders.RETRY_AFTER);

        assertThat(Long.parseLong(retryAfter)).isBetween(14L * 60, 15L * 60);
    }

    @Test
    void successResetsEmailAndIpCounter() throws Exception {
        failTimes(EMAIL, IP, 9);
        login(EMAIL, PASSWORD, IP).andExpect(status().isOk());

        failTimes(EMAIL, IP, 9);
        login(EMAIL, PASSWORD, IP).andExpect(status().isOk());
    }

    @Test
    void successfulLoginsAreNotCounted() throws Exception {
        for (int i = 0; i < 60; i++) {
            login(EMAIL, PASSWORD, IP).andExpect(status().isOk());
        }
    }

    @Test
    void unknownEmailIsCountedAndRejectedTheSameWay() throws Exception {
        failTimes(EMAIL, IP, 10);
        failTimes("none@test.com", IP, 10);

        MvcResult existing = login(EMAIL, WRONG, IP).andReturn();
        MvcResult unknown = login("none@test.com", WRONG, IP).andReturn();

        assertThat(unknown.getResponse().getStatus()).isEqualTo(existing.getResponse().getStatus()).isEqualTo(429);
        assertThat(unknown.getResponse().getContentAsString()).isEqualTo(existing.getResponse().getContentAsString());
    }

    @Test
    void ipIsLimitedAcrossEmails() throws Exception {
        for (int i = 0; i < 50; i++) {
            login("user" + i + "@test.com", WRONG, IP).andExpect(status().isUnauthorized());
        }

        login(EMAIL, PASSWORD, IP).andExpect(status().isTooManyRequests());
        login(EMAIL, PASSWORD, "198.51.100.9").andExpect(status().isOk());
    }

    @Test
    void emailIsLimitedAcrossIpsWithGenerousLimit() throws Exception {
        // 10개 IP에서 10번씩: 이메일+IP 한도(10) 안에서 이메일 한도(100)를 채운다
        for (int ip = 0; ip < 10; ip++) {
            failTimes(EMAIL, "10.0.0." + ip, 10);
        }

        login(EMAIL, PASSWORD, "10.0.1.1")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"));
    }

    @Test
    void blockedRequestDoesNotCountAgain() throws Exception {
        failTimes(EMAIL, IP, 10);
        for (int i = 0; i < 5; i++) {
            login(EMAIL, WRONG, IP).andExpect(status().isTooManyRequests());
        }

        // 막힌 요청은 IP·이메일 카운터를 늘리지 않는다 → 다른 IP의 진짜 주인은 이메일 한도까지 여유가 그대로
        assertThat(redisTemplate.opsForValue().get("rl:login_failure_email:" + SecureTokens.sha256(EMAIL)))
                .isEqualTo("10");
    }

    // ---------- 식별자 정규화 (email·login_id 공통) ----------

    @Test
    void emailLoginIgnoresCaseAsBefore() throws Exception {
        login("User@Test.COM", PASSWORD, IP).andExpect(status().isOk());
    }

    @Test
    void surroundingSpacesAreTrimmed() throws Exception {
        login(" user@test.com ", PASSWORD, IP).andExpect(status().isOk());
    }

    @Test
    void emailFailuresInAnyCaseShareOneLimit() throws Exception {
        failTimes("User@Test.com", IP, 5);
        failTimes(" USER@TEST.COM", IP, 5);

        login(EMAIL, PASSWORD, IP)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"));
        assertThat(redisTemplate.opsForValue().get("rl:login_failure_email:" + SecureTokens.sha256(EMAIL)))
                .isEqualTo("10");
    }

    @Test
    void successInAnotherCaseResetsTheSameEmailAndIpCounter() throws Exception {
        failTimes("USER@test.com", IP, 9);
        login("User@Test.com", PASSWORD, IP).andExpect(status().isOk());

        failTimes(EMAIL, IP, 9);
        login(EMAIL, PASSWORD, IP).andExpect(status().isOk());
    }

    @Test
    void studentAccountLogsInWithLoginIdInAnyCase() throws Exception {
        saveStudentAccount("minjun01");

        login("minjun01", PASSWORD, IP).andExpect(status().isOk());
        login(" MinJun01 ", PASSWORD, IP).andExpect(status().isOk());
        login("minjun01", WRONG, IP)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A001"));
    }

    @Test
    void loginIdFailuresInAnyCaseShareOneLimitPerIp() throws Exception {
        saveStudentAccount("minjun01");
        failTimes("Minjun01", IP, 4);
        failTimes(" minjun01 ", IP, 3);
        failTimes("MINJUN01", IP, 3);

        login("minjun01", PASSWORD, IP)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"));
        // 같은 학생이라도 다른 IP(진짜 주인)는 영향 없음
        login("minjun01", PASSWORD, "198.51.100.9").andExpect(status().isOk());
    }

    @Test
    void unknownLoginIdIsRejectedLikeAWrongPassword() throws Exception {
        saveStudentAccount("minjun01");

        MvcResult existing = login("minjun01", WRONG, IP).andReturn();
        MvcResult unknown = login("nobody01", WRONG, IP).andReturn();

        assertThat(unknown.getResponse().getStatus()).isEqualTo(existing.getResponse().getStatus()).isEqualTo(401);
        assertThat(unknown.getResponse().getContentAsString()).isEqualTo(existing.getResponse().getContentAsString());
    }

    private void saveStudentAccount(String loginId) {
        userRepository.save(User.createChild(loginId, passwordEncoder.encode(PASSWORD), "김민준", ChildOrigin.GUARDIAN));
    }

    private void failTimes(String email, String ip, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            login(email, WRONG, ip)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("A001"));
        }
    }

    private ResultActions login(String email, String password, String ip) throws Exception {
        return mockMvc.perform(AuthRequests.withCsrfHeader(post("/api/v1/auth/login"))
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    private void flushRedis() {
        redisTemplate.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
    }
}
