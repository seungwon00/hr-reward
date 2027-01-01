package com.seungwon.hrreward.studentaccount;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.global.auth.SecureTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 만 14세 이상 학생의 본인 가입 (SELF, 결정 8). 확인 순서: 코드 → 학생 상태(둘 다 L001, IP별로 셈) → 이미 계정 L002 → 로그인 ID 중복 L003.
// 유효한 코드 없이는 로그인 ID가 있는지 드러나지 않는다. L003은 코드+IP별로 따로 센다
class StudentAccountSignupApiTest extends StudentAccountApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long studentId;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        studentId = registerStudentId(storeId, owner, "김민준");
        setBirthDate(studentId, LocalDate.of(2012, 1, 1));
    }

    @Test
    void studentMakesTheirOwnAccountWithTheCode() throws Exception {
        String code = issueAccountCode(storeId, owner, studentId);

        signUp(code.toLowerCase(), " MinJun01 ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.loginId").value("minjun01"));

        Long account = accountUserId(studentId);
        assertThat(jdbcTemplate.queryForMap("SELECT account_type, child_origin, name, email FROM users WHERE id = ?",
                account))
                .containsEntry("account_type", "CHILD")
                .containsEntry("child_origin", "SELF")
                .containsEntry("name", "김민준")
                .containsEntry("email", null);
        assertThat(jdbcTemplate.queryForMap(
                "SELECT used_by, used_at IS NOT NULL AS used FROM student_account_link_codes WHERE student_id = ?",
                studentId)).containsEntry("used_by", account);
        assertThat(jdbcTemplate.queryForMap("""
                SELECT kind, consent_version, self_user_id, age_confirmed_by, self_age_confirmed_at, guardian_user_id
                FROM student_consents WHERE student_id = ? AND method = 'APP_SELF'""", studentId))
                .containsEntry("kind", "GRANT")
                .containsEntry("consent_version", SELF_VERSION)
                .containsEntry("self_user_id", account)
                .containsEntry("age_confirmed_by", owner)
                .containsEntry("self_age_confirmed_at", LocalDateTime.parse("2027-03-02T10:00:00"))
                .containsEntry("guardian_user_id", null);
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void selfConsentStaysOutOfTheAcademyConsentHistory() throws Exception {
        String before = getAs(owner, studentsUrl(storeId) + "/" + studentId)
                .andReturn().getResponse().getContentAsString();

        signUp(issueAccountCode(storeId, owner, studentId), "minjun01").andExpect(status().isCreated());

        // 학원 동의 이력·생년월일 동의 판단은 학생 계정 동의(APP_SELF)로 바뀌지 않는다
        getAs(owner, studentsUrl(storeId) + "/" + studentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consents", hasSize(1)))
                .andExpect(jsonPath("$.consents[0].method").value("PAPER"));
        String after = getAs(owner, studentsUrl(storeId) + "/" + studentId)
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<Boolean>read(after, "$.birthDateConsented"))
                .isEqualTo(JsonPath.<Boolean>read(before, "$.birthDateConsented"));
    }

    @Test
    void wrongCodeWithATakenLoginIdIsACodeFailureNotAConflict() throws Exception {
        Long other = registerStudentId(storeId, owner, "이서연");
        setBirthDate(other, LocalDate.of(2011, 1, 1));
        signUp(issueAccountCode(storeId, owner, other), "taken01").andExpect(status().isCreated());

        MvcResult takenId = signUp("ABCDEFGHJK", "taken01").andReturn();
        MvcResult freeId = signUp("ABCDEFGHJK", "free0001").andReturn();

        assertThat(takenId.getResponse().getStatus()).isEqualTo(400);
        assertThat(takenId.getResponse().getContentAsString())
                .isEqualTo(freeId.getResponse().getContentAsString())
                .contains("\"L001\"");
    }

    @Test
    void everyBadCodeGetsTheSameAnswer() throws Exception {
        String used = issueAccountCode(storeId, owner, studentId);
        signUp(used, "minjun01").andExpect(status().isCreated());

        Long expiring = registerStudentId(storeId, owner, "박만료");
        String expired = issueAccountCode(storeId, owner, expiring);
        Long leaving = registerStudentId(storeId, owner, "최퇴원");
        String ofLeft = issueAccountCode(storeId, owner, leaving);
        jdbcTemplate.update("UPDATE students SET status = 'LEFT', left_at = NOW(6), purge_after = '2028-03-01', "
                + "pin_hmac = NULL, pin_key_version = NULL, pin_issued_at = NULL WHERE id = ?", leaving);
        now("2027-03-09T10:00:00"); // 발급 + 7일

        for (String code : List.of(used, expired, ofLeft, "ABCDEFGHJK", "short")) {
            signUp(code, "newid001")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("L001"));
        }
    }

    @Test
    void codeFailuresAreLimitedPerIp() throws Exception {
        for (int i = 0; i < 10; i++) {
            signUp("ABCDEFGHJK", "newid001").andExpect(jsonPath("$.code").value("L001"));
        }

        String code = issueAccountCode(storeId, owner, studentId);
        signUp(code, "minjun01")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"));
        signUpFrom("198.51.100.9", code, "minjun01").andExpect(status().isCreated());
    }

    @Test
    void existingAccountAndTakenLoginIdDoNotCountAsCodeFailuresAndKeepTheCode() throws Exception {
        Long other = registerStudentId(storeId, owner, "이서연");
        setBirthDate(other, LocalDate.of(2011, 1, 1));
        signUp(issueAccountCode(storeId, owner, other), "taken01").andExpect(status().isCreated());
        String code = issueAccountCode(storeId, owner, studentId);

        for (int i = 0; i < 12; i++) {
            signUp(code, "taken01")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("L003"));
        }

        assertThat(redisTemplate.opsForValue().get("rl:student_account_signup_failure_ip:" + SecureTokens.sha256(IP)))
                .isIn(null, "0");
        signUp(code, "minjun01").andExpect(status().isCreated());
        // 계정이 생긴 뒤 같은 학생의 코드는 이미 쓰였다
        signUp(code, "minjun02").andExpect(jsonPath("$.code").value("L001"));
    }

    @Test
    void studentWithAnAccountMadeMeanwhileIsAConflict() throws Exception {
        String code = issueAccountCode(storeId, owner, studentId);
        // 코드를 발급한 뒤 보호자가 먼저 계정을 만든 상황 (생년월일을 비워 14세 미만 취급)
        setBirthDate(studentId, null);
        Long guardian = linkedGuardian(storeId, owner, studentId);
        guardianCreate(guardian, studentId, "byparent1").andExpect(status().isCreated());

        signUp(code, "minjun01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L002"));
    }

    @Test
    void takenLoginIdsAreLimitedPerCodeAndIp() throws Exception {
        Long other = registerStudentId(storeId, owner, "이서연");
        setBirthDate(other, LocalDate.of(2011, 1, 1));
        signUp(issueAccountCode(storeId, owner, other), "taken01").andExpect(status().isCreated());
        String code = issueAccountCode(storeId, owner, studentId);

        for (int i = 0; i < 20; i++) {
            signUp(code, "taken01").andExpect(jsonPath("$.code").value("L003"));
        }

        signUp(code, "free0001")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"));
        // 같은 코드라도 다른 IP, 같은 IP라도 코드 확인 실패 제한과는 별개
        signUpFrom("198.51.100.9", code, "free0001").andExpect(status().isCreated());
    }

    @Test
    void studentMustConfirmTheirAgeAndTheCurrentText() throws Exception {
        String code = issueAccountCode(storeId, owner, studentId);

        signUpJson(IP, """
                {"code":"%s","loginId":"minjun01","password":"%s","selfAgeConfirmed":false,"consentVersion":"%s"}"""
                .formatted(code, PASSWORD, SELF_VERSION))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        signUpJson(IP, """
                {"code":"%s","loginId":"minjun01","password":"%s","selfAgeConfirmed":true,"consentVersion":"SA-G-1"}"""
                .formatted(code, PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L007"));
        signUp(code, "ki@d1").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
        assertThat(accountUserId(studentId)).isNull();
    }

    @Test
    void signingUpTwiceAtOnceWithOneCodeMakesOneAccount() throws Exception {
        String code = issueAccountCode(storeId, owner, studentId);

        List<Callable<Integer>> calls = List.of(
                () -> signUp(code, "first001").andReturn().getResponse().getStatus(),
                () -> signUp(code, "second01").andReturn().getResponse().getStatus());
        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            statuses = executor.invokeAll(calls).stream().map(StudentAccountApiTestSupport::result).toList();
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 400);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE account_type = 'CHILD'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void consentFormIsPublic() throws Exception {
        mockMvc.perform(get("/api/v1/student-accounts/consent-form"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(SELF_VERSION))
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.purpose").isNotEmpty())
                .andExpect(jsonPath("$.retention").isNotEmpty())
                .andExpect(jsonPath("$.withdrawal").isNotEmpty());
    }
}
