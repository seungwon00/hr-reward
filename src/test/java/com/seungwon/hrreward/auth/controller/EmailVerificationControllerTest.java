package com.seungwon.hrreward.auth.controller;

import com.seungwon.hrreward.auth.AccountApiTestSupport;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.mail.MailMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmailVerificationControllerTest extends AccountApiTestSupport {

    private static final String EMAIL = "user@test.com";

    // ---------- 가입 시 발송 ----------

    @Test
    void signUpSendsCodeAndStoresOnlyHmacOfIt() throws Exception {
        Long userId = signUpOk(EMAIL);

        List<MailMessage> mails = emailSender.sentTo(EMAIL);
        assertThat(mails).hasSize(1);
        assertThat(mails.getFirst().subject()).isEqualTo("[HR Reward] 이메일 인증 코드");
        String code = emailSender.lastVerificationCode(EMAIL);
        assertThat(code).matches("\\d{6}");

        String key = "auth:email-verify:" + userId;
        Map<Object, Object> stored = redisTemplate.opsForHash().entries(key);
        assertThat(stored).containsEntry("attempts", "0");
        String codeHash = (String) stored.get("codeHash");
        // 평문 SHA-256이 아닌 HMAC (서버 키 없이는 10^6개를 대입해도 맞출 수 없음)
        assertThat(codeHash).hasSize(64)
                .isNotEqualTo(code)
                .isNotEqualTo(SecureTokens.sha256(userId + ":" + code))
                .isNotEqualTo(SecureTokens.sha256(code));
        assertThat(redisTemplate.getExpire(key)).isBetween(9L * 60, 10L * 60);
    }

    @Test
    void failedSignUpSendsNoMail() throws Exception {
        signUpOk(EMAIL);
        emailSender.clear();

        signUp(EMAIL, AGREED_TERMS).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("U002"));
        signUp("other@test.com", "[]").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A009"));

        assertThat(emailSender.sent()).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(1);
    }

    // ---------- 확인 ----------

    @Test
    void correctCodeVerifiesEmail() throws Exception {
        Long userId = signUpOk(EMAIL);
        String token = accessToken(EMAIL);
        getAs(token, "/api/v1/users/me").andExpect(jsonPath("$.emailVerified").value(false));

        verify(token, emailSender.lastVerificationCode(EMAIL)).andExpect(status().isNoContent());

        getAs(token, "/api/v1/users/me").andExpect(jsonPath("$.emailVerified").value(true));
        assertThat(redisTemplate.hasKey("auth:email-verify:" + userId)).isFalse();
    }

    @Test
    void fifthWrongCodeInvalidatesTheCode() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);
        String code = emailSender.lastVerificationCode(EMAIL);
        String wrong = wrongCode(code);

        for (int i = 0; i < 4; i++) {
            verify(token, wrong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A006"));
        }
        verify(token, wrong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A007"));
        verify(token, code).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A007"));
    }

    @Test
    void expiredCodeIsRejected() throws Exception {
        Long userId = signUpOk(EMAIL);
        String token = accessToken(EMAIL);
        String code = emailSender.lastVerificationCode(EMAIL);
        redisTemplate.delete("auth:email-verify:" + userId); // TTL 만료와 같은 상태

        verify(token, code).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A007"));
    }

    @Test
    void concurrentWrongCodesAreCountedExactly() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);
        String wrong = wrongCode(emailSender.lastVerificationCode(EMAIL));

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> verify(token, wrong).andReturn().getResponse().getContentAsString());
        }
        List<String> bodies = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(10)) {
            for (Future<String> future : executor.invokeAll(tasks)) {
                bodies.add(future.get());
            }
        }

        // 1~4번째 오답은 A006, 5번째에 코드가 지워지고 나머지는 모두 A007
        assertThat(bodies).filteredOn(b -> b.contains("A006")).hasSize(4);
        assertThat(bodies).filteredOn(b -> b.contains("A007")).hasSize(6);
    }

    @Test
    void codeMustBeSixDigits() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);

        verify(token, "12345").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
        verify(token, "abcdef").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
    }

    @Test
    void verifyIsLimitedPerUser() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);
        String wrong = wrongCode(emailSender.lastVerificationCode(EMAIL));

        for (int i = 0; i < 10; i++) {
            verify(token, wrong).andExpect(status().isBadRequest());
        }
        verify(token, wrong).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("C008"));
    }

    // ---------- 재발송 ----------

    // 웹 가입 흐름 그대로: 가입(인증 메일 1통) → 바로 로그인 → 인증 화면에서 "코드 다시 받기"(새 코드 메일)
    @Test
    void webSignUpFlowSendsCodeOnSignUpAndNewCodeOnResend() throws Exception {
        signUpOk(EMAIL);
        assertThat(emailSender.sentTo(EMAIL)).singleElement()
                .extracting(MailMessage::subject).isEqualTo("[HR Reward] 이메일 인증 코드");
        String first = emailSender.lastVerificationCode(EMAIL);

        String token = accessToken(EMAIL);
        passCooldown();
        send(token).andExpect(status().isAccepted());

        List<MailMessage> mails = emailSender.sentTo(EMAIL);
        assertThat(mails).hasSize(2);
        assertThat(mails.get(1).subject()).isEqualTo("[HR Reward] 이메일 인증 코드");
        String second = emailSender.lastVerificationCode(EMAIL);
        assertThat(redisTemplate.opsForHash().get("auth:email-verify:" + userIdOf(EMAIL), "codeHash")).isNotNull();
        if (!first.equals(second)) {
            verify(token, first).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A006"));
        }
        verify(token, second).andExpect(status().isNoContent());
    }

    @Test
    void resendWithin60SecondsIsLimited() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);

        send(token)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"))
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        assertThat(emailSender.sentTo(EMAIL)).hasSize(1);
    }

    @Test
    void resendReplacesPreviousCode() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);
        String first = emailSender.lastVerificationCode(EMAIL);
        passCooldown();

        send(token).andExpect(status().isAccepted());
        String second = emailSender.lastVerificationCode(EMAIL);

        assertThat(emailSender.sentTo(EMAIL)).hasSize(2);
        if (!first.equals(second)) {
            verify(token, first).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("A006"));
        }
        verify(token, second).andExpect(status().isNoContent());
    }

    @Test
    void resendIsLimitedToFivePerHour() throws Exception {
        signUpOk(EMAIL); // 가입 때 1번
        String token = accessToken(EMAIL);
        for (int i = 0; i < 4; i++) {
            passCooldown();
            send(token).andExpect(status().isAccepted());
        }

        passCooldown();
        send(token).andExpect(status().isTooManyRequests());
        assertThat(emailSender.sentTo(EMAIL)).hasSize(5);
    }

    @Test
    void alreadyVerifiedEmailIsRejected() throws Exception {
        signUpOk(EMAIL);
        String token = accessToken(EMAIL);
        verify(token, emailSender.lastVerificationCode(EMAIL)).andExpect(status().isNoContent());

        send(token).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("A005"));
        verify(token, "123456").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("A005"));
    }

    @Test
    void requiresLogin() throws Exception {
        mockMvc.perform(post("/api/v1/auth/email-verification/send")).andExpect(status().isUnauthorized());
        postJson("/api/v1/auth/email-verification/verify", "{\"code\":\"123456\"}")
                .andExpect(status().isUnauthorized());
    }

    // ---------- 가입 요청 제한 ----------

    @Test
    void signUpIsLimitedPerIp() throws Exception {
        for (int i = 0; i < 10; i++) {
            signUp("user" + i + "@test.com", AGREED_TERMS).andExpect(status().isCreated());
        }

        signUp("user10@test.com", AGREED_TERMS)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"));
        assertThat(emailSender.sentTo("user10@test.com")).isEmpty();
    }

    // ---------- helpers ----------

    private ResultActions send(String token) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/email-verification/send")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions verify(String token, String code) throws Exception {
        return postAs(token, "/api/v1/auth/email-verification/verify", "{\"code\":\"" + code + "\"}");
    }

    // 60초 쿨다운이 지난 상태로 만든다 (1시간 한도 카운터는 그대로)
    private void passCooldown() {
        redisTemplate.delete(redisTemplate.keys("rl:email_code_send_user_cooldown:*"));
    }

    private Long userIdOf(String email) {
        return jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private static String wrongCode(String code) {
        return code.equals("000000") ? "111111" : "000000";
    }
}
