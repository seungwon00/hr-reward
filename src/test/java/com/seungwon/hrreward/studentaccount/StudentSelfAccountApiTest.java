package com.seungwon.hrreward.studentaccount;

import com.seungwon.hrreward.global.auth.SecureTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학생 본인의 비밀번호 변경·계정 삭제 (계획 11장): SELF 계정만(GUARDIAN은 L004), 현재 비밀번호로 확인(틀리면 L008, 사용자별로 센다).
// 성공하면 모든 기기에서 로그아웃되고, 응답이 이 기기의 리프레시 쿠키를 로그아웃 API와 같이 만료시킨다
class StudentSelfAccountApiTest extends StudentAccountApiTestSupport {

    private static final String ME = "/api/v1/me/student";
    private static final String NEW_PASSWORD = "newPassword456!";

    private Long owner;
    private Long storeId;
    private Long studentId;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        studentId = registerStudentId(storeId, owner, "김민준");
    }

    private Long selfAccount(String loginId) throws Exception {
        signUp(issueAccountCode(storeId, owner, studentId), loginId).andExpect(status().isCreated());
        return accountUserId(studentId);
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return mockMvc.perform(post(ME + "/password").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next)));
    }

    private ResultActions deleteAccount(String token, String password) throws Exception {
        return mockMvc.perform(delete(ME + "/account").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"%s\"}".formatted(password)));
    }

    private ResultActions changePasswordAs(Long account, String current, String next) throws Exception {
        return perform(post(ME + "/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next)), account);
    }

    private ResultActions deleteAccountAs(Long account, String password) throws Exception {
        return perform(delete(ME + "/account").contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"%s\"}".formatted(password)), account);
    }

    private static void assertRefreshCookieExpired(MvcResult result) {
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .startsWith("hr_rt=;").contains("Max-Age=0", "Path=/api/v1/auth");
    }

    private void assertAnonymized(Long account) {
        assertThat(jdbcTemplate.queryForMap("SELECT login_id, name, password, status FROM users WHERE id = ?", account))
                .containsEntry("login_id", null)
                .containsEntry("name", "탈퇴한 학생")
                .containsEntry("password", null)
                .containsEntry("status", "WITHDRAWN");
        assertThat(accountUserId(studentId)).isNull();
    }

    // ---------------- 비밀번호 변경 ----------------

    @Test
    void selfAccountChangesItsPasswordAndEveryDeviceIsLoggedOut() throws Exception {
        selfAccount("minjun01");
        String token = accessToken("minjun01", PASSWORD);
        String otherDevice = accessToken("minjun01", PASSWORD);

        MvcResult result = changePassword(token, PASSWORD, NEW_PASSWORD)
                .andExpect(status().isNoContent())
                .andReturn();

        assertRefreshCookieExpired(result);
        for (String old : List.of(token, otherDevice)) {
            mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + old))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("A011"));
        }
        loginWith("minjun01", PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A001"));
        loginWith("minjun01", NEW_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void accountMadeByAGuardianCannotChangeItsOwnPassword() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, studentId);
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());

        changePasswordAs(accountUserId(studentId), PASSWORD, NEW_PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("L004"));
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void wrongCurrentPasswordIsL008AndChangesNothing() throws Exception {
        Long account = selfAccount("minjun01");

        changePasswordAs(account, "wrongPassword1!", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("L008"));

        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
        getAs(account, ME).andExpect(status().isOk());
    }

    @Test
    void newPasswordFollowsThePasswordPolicy() throws Exception {
        Long account = selfAccount("minjun01");

        changePasswordAs(account, PASSWORD, "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    // 틀린 현재 비밀번호만 사용자별로 센다 (변경·삭제 같은 카운터). 한도를 넘으면 맞는 비밀번호도 잠시 429
    @Test
    void wrongPasswordsAreLimitedPerUserAcrossChangeAndDelete() throws Exception {
        Long account = selfAccount("minjun01");

        for (int i = 0; i < 5; i++) {
            changePasswordAs(account, "wrongPassword1!", NEW_PASSWORD).andExpect(jsonPath("$.code").value("L008"));
            deleteAccountAs(account, "wrongPassword1!").andExpect(jsonPath("$.code").value("L008"));
        }

        changePasswordAs(account, PASSWORD, NEW_PASSWORD).andExpect(status().isTooManyRequests());
        deleteAccountAs(account, PASSWORD).andExpect(status().isTooManyRequests());
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void successAndPolicyErrorsAreNotCounted() throws Exception {
        Long account = selfAccount("minjun01");
        for (int i = 0; i < 10; i++) {
            changePasswordAs(account, PASSWORD, "short").andExpect(status().isBadRequest());
        }
        changePasswordAs(account, PASSWORD, NEW_PASSWORD).andExpect(status().isNoContent());
        assertThat(redisTemplate.opsForValue().get("rl:student_self_password_failure_user:"
                + SecureTokens.sha256(String.valueOf(account))))
                .isIn(null, "0");
    }

    // ---------------- 계정 삭제 ----------------

    @Test
    void selfAccountDeletesItselfAndTheLoginIdCanBeUsedAgain() throws Exception {
        Long account = selfAccount("minjun01");
        String token = accessToken("minjun01", PASSWORD);

        MvcResult result = deleteAccount(token, PASSWORD)
                .andExpect(status().isNoContent())
                .andReturn();

        assertRefreshCookieExpired(result);
        assertAnonymized(account);
        mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A011"));
        loginWith("minjun01", PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A001"));
        // 본인 동의 기록(APP_SELF)은 증빙으로 남는다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_consents WHERE student_id = ? AND method = 'APP_SELF'",
                Integer.class, studentId)).isEqualTo(1);

        signUp(issueAccountCode(storeId, owner, studentId), "minjun01").andExpect(status().isCreated());
    }

    @Test
    void wrongPasswordDeletesNothing() throws Exception {
        Long account = selfAccount("minjun01");

        deleteAccountAs(account, "wrongPassword1!")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("L008"));

        assertThat(accountUserId(studentId)).isEqualTo(account);
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void accountMadeByAGuardianCannotDeleteItself() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, studentId);
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());
        Long account = accountUserId(studentId);

        deleteAccountAs(account, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("L004"));
        assertThat(accountUserId(studentId)).isEqualTo(account);
    }

    // ---------------- 원장 해제와 겹칠 때 ----------------

    // 학생 행을 먼저 잠가 원장 해제와 줄을 세운다: 어느 쪽이 먼저든 계정은 익명화된 채로 끝나고 되살아나지 않는다
    @Test
    void selfChangesWhileTheAcademyUnlinksNeverBringTheAccountBack() throws Exception {
        for (int round = 0; round < 6; round++) {
            String loginId = "minjun0" + round;
            Long account = selfAccount(loginId);
            boolean deleting = round % 2 == 1;

            List<Callable<Integer>> calls = List.of(
                    () -> (deleting ? deleteAccountAs(account, PASSWORD)
                            : changePasswordAs(account, PASSWORD, NEW_PASSWORD)).andReturn().getResponse().getStatus(),
                    () -> deleteAs(owner, academyUrl(storeId, studentId) + "/account")
                            .andReturn().getResponse().getStatus());
            List<Integer> statuses = runAtOnce(calls);

            String action = deleting ? "본인 삭제" : "본인 비밀번호 변경";
            // 원장 해제가 먼저면 본인 요청은 로그아웃된 토큰(401) 또는 계정 없음(404)
            assertThat(statuses.get(0)).as(action).isIn(204, 401, 404);
            if (deleting) {
                assertThat(statuses).as("삭제는 한쪽만").contains(204);
                assertThat(statuses.get(1)).as("원장 해제").isIn(204, 404);
            } else {
                assertThat(statuses.get(1)).as("원장 해제").isEqualTo(204);
            }
            assertAnonymized(account);
            loginWith(loginId, PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A001"));
            loginWith(loginId, NEW_PASSWORD).andExpect(status().isUnauthorized());
        }
    }
}
