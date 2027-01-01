package com.seungwon.hrreward.auth.controller;

import com.seungwon.hrreward.auth.AuthRequests;
import com.seungwon.hrreward.global.mail.RecordingEmailSender;
import com.seungwon.hrreward.store.StoreApiTestSupport;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학생 계정(CHILD) 권한 (설계 academy.md 4.4, 감사 문서 6.1): 토큰은 ROLE_CHILD만 →
// 내 정보·모든 기기 로그아웃·학생 조회(/me/student/**)만 되고 나머지는 403 A013. /me/student/**는 일반 계정이면 403
class StudentAccountAccessTest extends StoreApiTestSupport {

    private static final String PASSWORD = "password123!";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RecordingEmailSender emailSender;

    private Long child;

    @BeforeEach
    void setUp() {
        emailSender.clear();
        child = createChildUser(ChildOrigin.GUARDIAN);
    }

    @Test
    void studentAccountSeesItselfWithoutEmail() throws Exception {
        getAs(child, "/api/v1/users/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("CHILD"))
                .andExpect(jsonPath("$.loginId").isString())
                .andExpect(jsonPath("$.email").value(nullValue()))
                .andExpect(jsonPath("$.emailVerified").value(false));
    }

    @Test
    void standardAccountSeesEmailAndNoLoginId() throws Exception {
        getAs(createUser(), "/api/v1/users/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("STANDARD"))
                .andExpect(jsonPath("$.loginId").value(nullValue()))
                .andExpect(jsonPath("$.email").isString());
    }

    @Test
    void studentAccountCanLogOutEverywhere() throws Exception {
        perform(AuthRequests.withCsrfHeader(post("/api/v1/auth/logout-all")), child)
                .andExpect(status().isNoContent());
    }

    @Test
    void studentAccountPassesSecurityForStudentApis() throws Exception {
        // 시큐리티는 통과한다. 이 계정은 연결된 학생이 없어 404 (E001)
        getAs(child, "/api/v1/me/student")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E001"));
    }

    @Test
    void standardAccountCannotUseStudentApis() throws Exception {
        getAs(createUser(), "/api/v1/me/student")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
        getAs(createUnverifiedUser(), "/api/v1/me/student")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A008"));
    }

    @Test
    void studentAccountCannotUseEmailVerification() throws Exception {
        postAs(child, "/api/v1/auth/email-verification/send")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        postAs(child, "/api/v1/auth/email-verification/verify", "{\"code\":\"123456\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        assertThat(emailSender.sent()).isEmpty();
    }

    @Test
    void studentAccountCannotUseOtherApis() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);

        getAs(child, "/api/v1/me/stores")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        postAs(child, "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        postAs(child, "/api/v1/stores", "{\"name\":\"학생 매장\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        getAs(child, "/api/v1/stores/" + storeId + "/members")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        getAs(child, "/api/v1/guardian/children")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        postAs(child, "/api/v1/guardian/links", "{\"code\":\"ABCDEFGHJK\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A013"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM store_members WHERE user_id = ?",
                Integer.class, child)).isZero();
    }

    @Test
    void passwordResetCannotTargetALoginId() throws Exception {
        mockMvc.perform(AuthRequests.withCsrfHeader(post("/api/v1/auth/password-reset/request"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"kid01\"}"))
                .andExpect(status().isBadRequest());
        assertThat(emailSender.sent()).isEmpty();
    }

    @Test
    void studentAccountLogsInWithLoginIdAndGetsAStudentToken() throws Exception {
        Long id = userRepository.save(User.createChild("minjun01", passwordEncoder.encode(PASSWORD), "김민준",
                ChildOrigin.SELF)).getId();

        String body = mockMvc.perform(AuthRequests.login("minjun01", PASSWORD))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String payload = TokenPayloads.of(body);
        assertThat(payload).contains("\"sub\":\"" + id + "\"").contains("\"at\":\"CHILD\"").contains("\"ev\":false");
    }

    @Test
    void suspendedStudentAccountCannotLogIn() throws Exception {
        userRepository.save(User.createChild("minjun01", passwordEncoder.encode(PASSWORD), "김민준",
                ChildOrigin.GUARDIAN));
        jdbcTemplate.update("UPDATE users SET status = 'SUSPENDED' WHERE login_id = 'minjun01'");

        mockMvc.perform(AuthRequests.login("minjun01", PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A001"));
    }
}
