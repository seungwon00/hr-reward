package com.seungwon.hrreward.studentaccount;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.global.auth.SecureTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보호자가 만드는 학생 계정 (GUARDIAN, 결정 4·8): 만 14세 미만 자녀만, 연결된 보호자 누구나 관리.
// 학생 본인이 만든 계정(SELF)은 보호자가 조회만
class GuardianStudentAccountApiTest extends StudentAccountApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long studentId;
    private Long guardian;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        studentId = registerStudentId(storeId, owner, "김민준");
        guardian = linkedGuardian(storeId, owner, studentId);
    }

    @Test
    void guardianCreatesAnAccountForAChildUnder14AndTheChildLogsIn() throws Exception {
        setBirthDate(studentId, LocalDate.of(2016, 5, 1));

        guardianCreate(guardian, studentId, " MinJun01 ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.loginId").value("minjun01"))
                .andExpect(jsonPath("$.origin").value("GUARDIAN"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.manageable").value(true));

        Long account = accountUserId(studentId);
        assertThat(jdbcTemplate.queryForMap("SELECT account_type, child_origin, name FROM users WHERE id = ?", account))
                .containsEntry("account_type", "CHILD")
                .containsEntry("child_origin", "GUARDIAN")
                .containsEntry("name", "김민준");
        assertThat(jdbcTemplate.queryForMap("""
                SELECT guardian_user_id, student_id, consent_version FROM child_account_guardians WHERE child_user_id = ?
                """, account))
                .containsEntry("guardian_user_id", guardian)
                .containsEntry("student_id", studentId)
                .containsEntry("consent_version", GUARDIAN_VERSION);
        String token = accessToken("minjun01", PASSWORD);
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("CHILD"));
    }

    @Test
    void childWithoutABirthDateCountsAsUnder14() throws Exception {
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());
    }

    @Test
    void childAged14OrOlderNeedsTheAcademyCode() throws Exception {
        setBirthDate(studentId, LocalDate.of(2013, 3, 2)); // 오늘(2027-03-02) 만 14세

        guardianCreate(guardian, studentId, "minjun01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L005"));
        assertThat(accountUserId(studentId)).isNull();
    }

    @Test
    void oneAccountPerStudentAndLoginIdsAreUnique() throws Exception {
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());

        guardianCreate(guardian, studentId, "minjun02")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L002"));

        Long sibling = registerStudentId(storeId, owner, "김서연");
        Long siblingGuardian = linkedGuardian(storeId, owner, sibling);
        guardianCreate(siblingGuardian, sibling, "MINJUN01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L003"));
    }

    @Test
    void loginIdFollowsTheDatabaseRule() throws Exception {
        for (String bad : List.of("ki@d1", "abc", "a".repeat(21), "kid_01", "김민준1")) {
            guardianCreate(guardian, studentId, bad)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("C001"));
        }
        assertThat(accountUserId(studentId)).isNull();
    }

    @Test
    void consentVersionMustBeTheCurrentText() throws Exception {
        postAs(guardian, accountUrl(studentId), """
                {"loginId":"minjun01","password":"%s","consentVersion":"SA-G-0"}""".formatted(PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L007"));
    }

    @Test
    void consentFormReturnsTheGuardianText() throws Exception {
        getAs(guardian, accountUrl(studentId) + "/consent-form")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(GUARDIAN_VERSION))
                .andExpect(jsonPath("$.title").isNotEmpty())
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.purpose").isNotEmpty())
                .andExpect(jsonPath("$.retention").isNotEmpty())
                .andExpect(jsonPath("$.withdrawal").isNotEmpty());
    }

    @Test
    void unlinkedGuardianCannotSeeOrCreate() throws Exception {
        Long stranger = createUser();

        guardianCreate(stranger, studentId, "minjun01")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("G003"));
        getAs(stranger, accountUrl(studentId)).andExpect(status().isNotFound());
        guardianCreate(stranger, 999_999L, "minjun01")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("G003"));
    }

    @Test
    void noAccountYetIsNoContent() throws Exception {
        getAs(guardian, accountUrl(studentId)).andExpect(status().isNoContent());
    }

    @Test
    void anotherLinkedGuardianManagesTheAccountAndItSurvivesTheCreatorUnlinking() throws Exception {
        Long other = linkedGuardian(storeId, owner, studentId);
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());
        String oldToken = accessToken("minjun01", PASSWORD);

        // 만든 보호자가 연결을 끊어도 계정은 남고, 다른 보호자가 관리한다
        deleteAs(guardian, childUrl(studentId)).andExpect(status().isNoContent());
        postAs(other, accountUrl(studentId) + "/password", "{\"password\":\"newPassword456!\"}")
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A011"));
        loginWith("minjun01", PASSWORD).andExpect(status().isUnauthorized());
        loginWith("minjun01", "newPassword456!").andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at IS NULL FROM users WHERE id = ?",
                Boolean.class, accountUserId(studentId))).isTrue();
    }

    @Test
    void suspendedAccountCannotLogInUntilResumed() throws Exception {
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());
        String token = accessToken("minjun01", PASSWORD);

        postAs(guardian, accountUrl(studentId) + "/suspend").andExpect(status().isNoContent());
        getAs(guardian, accountUrl(studentId)).andExpect(jsonPath("$.status").value("SUSPENDED"));
        loginWith("minjun01", PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A001"));
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());

        postAs(guardian, accountUrl(studentId) + "/resume").andExpect(status().isNoContent());
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void deletedAccountIsAnonymizedAndTheLoginIdCanBeUsedAgain() throws Exception {
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());
        Long account = accountUserId(studentId);

        deleteAs(guardian, accountUrl(studentId)).andExpect(status().isNoContent());

        assertThat(accountUserId(studentId)).isNull();
        assertThat(jdbcTemplate.queryForMap("SELECT login_id, name, password, status FROM users WHERE id = ?", account))
                .containsEntry("login_id", null)
                .containsEntry("name", "탈퇴한 학생")
                .containsEntry("password", null)
                .containsEntry("status", "WITHDRAWN");
        loginWith("minjun01", PASSWORD).andExpect(status().isUnauthorized());
        // 동의 증빙은 남는다
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM child_account_guardians WHERE child_user_id = ?",
                Integer.class, account)).isEqualTo(1);
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());
    }

    @Test
    void managingWithoutAnAccountIsNotFound() throws Exception {
        postAs(guardian, accountUrl(studentId) + "/suspend")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("L006"));
        deleteAs(guardian, accountUrl(studentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("L006"));
    }

    @Test
    void guardianSeesButCannotManageAnAccountTheStudentMade() throws Exception {
        setBirthDate(studentId, LocalDate.of(2012, 1, 1));
        signUp(issueAccountCode(storeId, owner, studentId), "minjun01").andExpect(status().isCreated());

        getAs(guardian, accountUrl(studentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value("SELF"))
                .andExpect(jsonPath("$.manageable").value(false));
        postAs(guardian, accountUrl(studentId) + "/password", "{\"password\":\"newPassword456!\"}")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("L004"));
        postAs(guardian, accountUrl(studentId) + "/suspend")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("L004"));
        deleteAs(guardian, accountUrl(studentId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("L004"));
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void takenLoginIdsAreLimitedPerGuardian() throws Exception {
        Long sibling = registerStudentId(storeId, owner, "김서연");
        linkWith(guardian, issueLinkCode(storeId, owner, sibling)).andExpect(status().isCreated());
        guardianCreate(guardian, studentId, "taken01").andExpect(status().isCreated());

        for (int i = 0; i < 20; i++) {
            guardianCreate(guardian, sibling, "taken01").andExpect(jsonPath("$.code").value("L003"));
        }

        guardianCreate(guardian, sibling, "free0001")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"));
        // 다른 보호자는 영향 없음
        Long other = linkedGuardian(storeId, owner, sibling);
        guardianCreate(other, sibling, "free0001").andExpect(status().isCreated());
    }

    @Test
    void otherFailuresDoNotCountTowardTheTakenLoginIdLimit() throws Exception {
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());

        for (int i = 0; i < 25; i++) {
            guardianCreate(guardian, studentId, "minjun02").andExpect(jsonPath("$.code").value("L002"));
        }

        assertThat(redisTemplate.opsForValue().get("rl:student_account_create_login_id_taken_user:"
                + SecureTokens.sha256(String.valueOf(guardian)))).isIn(null, "0");
    }

    @Test
    void guardianManagingWhileTheAcademyUnlinksNeverBringsTheAccountBack() throws Exception {
        // 보호자 재설정·정지와 원장 해제가 겹쳐도 해제(익명화)가 되써지지 않는다. 순서는 매번 다를 수 있어 여러 번 돌린다
        String[] actions = {"/password", "/suspend"};
        for (int round = 0; round < 6; round++) {
            String loginId = "race" + round + "kid";
            guardianCreate(guardian, studentId, loginId).andExpect(status().isCreated());
            Long account = accountUserId(studentId);
            String action = actions[round % 2];

            List<Callable<Integer>> calls = List.of(
                    () -> postAs(guardian, accountUrl(studentId) + action,
                            "{\"password\":\"newPassword456!\"}").andReturn().getResponse().getStatus(),
                    () -> deleteAs(owner, studentsUrl(storeId) + "/" + studentId + "/account")
                            .andReturn().getResponse().getStatus());
            List<Integer> statuses = runAtOnce(calls);

            assertThat(statuses.get(1)).as("원장 해제").isEqualTo(204);
            assertThat(statuses.get(0)).as("보호자 " + action).isIn(204, 404);
            assertThat(jdbcTemplate.queryForMap("SELECT login_id, name, password, status FROM users WHERE id = ?",
                    account))
                    .containsEntry("login_id", null)
                    .containsEntry("name", "탈퇴한 학생")
                    .containsEntry("password", null)
                    .containsEntry("status", "WITHDRAWN");
            assertThat(accountUserId(studentId)).isNull();
            loginWith(loginId, PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("A001"));
            loginWith(loginId, "newPassword456!").andExpect(status().isUnauthorized());
        }
    }

    @Test
    void sameLoginIdForTwoChildrenAtOnceGivesOneConflict() throws Exception {
        Long sibling = registerStudentId(storeId, owner, "김서연");
        Long siblingGuardian = linkedGuardian(storeId, owner, sibling);

        List<Callable<String>> calls = List.of(
                () -> guardianCreate(guardian, studentId, "twin0001").andReturn().getResponse().getContentAsString(),
                () -> guardianCreate(siblingGuardian, sibling, "twin0001").andReturn().getResponse().getContentAsString());
        List<String> bodies = runAtOnce(calls);

        assertThat(bodies).filteredOn(b -> b.contains("\"loginId\":\"twin0001\"")).hasSize(1);
        assertThat(bodies).filteredOn(b -> b.contains("\"L003\"")).hasSize(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE login_id = 'twin0001'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void twoGuardiansCreatingAtOnceMakeOnlyOneAccount() throws Exception {
        Long other = linkedGuardian(storeId, owner, studentId);

        List<Callable<Integer>> calls = List.of(
                () -> guardianCreate(guardian, studentId, "first001").andReturn().getResponse().getStatus(),
                () -> guardianCreate(other, studentId, "second01").andReturn().getResponse().getStatus());
        List<Integer> statuses = runAtOnce(calls);

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE account_type = 'CHILD'",
                Integer.class)).isEqualTo(1);
        Long linked = accountUserId(studentId);
        String loginId = jdbcTemplate.queryForObject("SELECT login_id FROM users WHERE id = ?", String.class, linked);
        assertThat(loginId).isIn("first001", "second01");
        String loser = loginId.equals("first001") ? "second01" : "first001";
        loginWith(loser, PASSWORD).andExpect(status().isUnauthorized());
        String body = getAs(guardian, accountUrl(studentId)).andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(body, "$.loginId")).isEqualTo(loginId);
    }
}
