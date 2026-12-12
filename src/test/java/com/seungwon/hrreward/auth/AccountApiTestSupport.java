package com.seungwon.hrreward.auth;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.attendance.MutableClock;
import com.seungwon.hrreward.global.mail.RecordingEmailSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 가입·이메일 인증·약관 통합 테스트 공통: 실제 API로 가입·로그인하고, 시계를 고정할 수 있다
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AccountApiTestSupport.ClockTestConfig.class})
public abstract class AccountApiTestSupport {

    protected static final String PASSWORD = "password123!";
    protected static final String TERMS_VERSION = "2026-12-01";
    protected static final String AGREED_TERMS = """
            [{"type":"SERVICE","version":"2026-12-01"},{"type":"PRIVACY","version":"2026-12-01"}]""";

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockTestConfig {
        @Bean
        @Primary
        MutableClock mutableClock() {
            return new MutableClock();
        }
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected StringRedisTemplate redisTemplate;

    @Autowired
    protected RecordingEmailSender emailSender;

    @Autowired
    protected MutableClock clock;

    // 메일 기록·Redis는 컨텍스트를 함께 쓰는 다른 테스트 클래스가 남겨 둘 수 있어 시작할 때도 비운다
    @BeforeEach
    void startClean() {
        flushRedis();
        emailSender.clear();
    }

    @AfterEach
    void cleanUpAccounts() {
        jdbcTemplate.update("DELETE FROM store_members");
        jdbcTemplate.update("DELETE FROM stores");
        jdbcTemplate.update("DELETE FROM user_terms_agreements");
        jdbcTemplate.update("DELETE FROM users");
        // 테스트에서 추가한 약관 버전만 지운다 (V10이 넣은 버전은 유지)
        jdbcTemplate.update("DELETE FROM terms WHERE version <> ?", TERMS_VERSION);
        flushRedis();
        emailSender.clear();
        clock.reset();
    }

    private void flushRedis() {
        redisTemplate.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
    }

    protected void now(String localDateTime) {
        clock.setNow(LocalDateTime.parse(localDateTime));
    }

    protected ResultActions signUp(String email, String agreedTermsJson) throws Exception {
        return postJson("/api/v1/auth/signup", """
                {"email":"%s","password":"%s","name":"홍길동","phone":"01012345678","agreedTerms":%s}
                """.formatted(email, PASSWORD, agreedTermsJson));
    }

    protected Long signUpOk(String email) throws Exception {
        String body = signUp(email, AGREED_TERMS).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.userId")).longValue();
    }

    protected String accessToken(String email) throws Exception {
        String body = postJson("/api/v1/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    protected ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    protected ResultActions postAs(String accessToken, String url, String body) throws Exception {
        return mockMvc.perform(post(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    protected ResultActions getAs(String accessToken, String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }
}
