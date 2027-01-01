package com.seungwon.hrreward.studentaccount;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.global.auth.SecureTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 원장·실장의 학생 계정 관리 (결정 8): 만 14세 이상 확인 후 학생 연결 코드 발급, 학생 본인 계정(SELF) 임시 비밀번호, 연결 해제
class AcademyStudentAccountApiTest extends StudentAccountApiTestSupport {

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
    void managerMustConfirmTheStudentIs14OrOlder() throws Exception {
        postAs(owner, academyUrl(storeId, studentId) + "/account-codes", "{}")
                .andExpect(status().isBadRequest());
        postAs(owner, academyUrl(storeId, studentId) + "/account-codes", "{\"ageConfirmed\":false}")
                .andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_account_link_codes", Integer.class)).isZero();
    }

    @Test
    void codeIsShownOnceWithNoStoreAndOnlyItsHashIsKept() throws Exception {
        String body = issueAccountCodeAs(owner, storeId, studentId)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.expiresAt").value("2027-03-09T10:00:00"))
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(body, "$.code");

        assertThat(jdbcTemplate.queryForMap("""
                SELECT code_hash, created_by, age_confirmed_at FROM student_account_link_codes WHERE student_id = ?
                """, studentId))
                .containsEntry("code_hash", SecureTokens.sha256(code))
                .containsEntry("created_by", owner);
        getAs(owner, academyUrl(storeId, studentId) + "/account")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account").doesNotExist())
                .andExpect(jsonPath("$.activeCode.expiresAt").value("2027-03-09T10:00:00"))
                .andExpect(jsonPath("$.activeCode.code").doesNotExist());
    }

    @Test
    void studentUnder14ByBirthDateGetsNoCodeButNoBirthDateIsAllowed() throws Exception {
        setBirthDate(studentId, LocalDate.of(2013, 3, 3)); // 내일 만 14세
        issueAccountCodeAs(owner, storeId, studentId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L005"));

        setBirthDate(studentId, null); // 생년월일이 없으면 원장 확인으로 발급
        issueAccountCodeAs(owner, storeId, studentId).andExpect(status().isCreated());
    }

    @Test
    void reissuingRevokesTheOldCodeAndRevokeLeavesNone() throws Exception {
        String first = issueAccountCode(storeId, owner, studentId);
        String second = issueAccountCode(storeId, owner, studentId);

        signUp(first, "minjun01").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("L001"));
        deleteAs(owner, academyUrl(storeId, studentId) + "/account-codes/active").andExpect(status().isNoContent());
        signUp(second, "minjun01").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("L001"));
        getAs(owner, academyUrl(storeId, studentId) + "/account").andExpect(jsonPath("$.activeCode").doesNotExist());
    }

    @Test
    void noCodeForAStudentWhoAlreadyHasAnAccountOrIsNotActive() throws Exception {
        signUp(issueAccountCode(storeId, owner, studentId), "minjun01").andExpect(status().isCreated());
        issueAccountCodeAs(owner, storeId, studentId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("L002"));

        Long left = registerStudentId(storeId, owner, "이퇴원");
        postAs(owner, studentsUrl(storeId) + "/" + left + "/leave").andExpect(status().isOk());
        issueAccountCodeAs(owner, storeId, left)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E003"));
    }

    @Test
    void managerSeesTheAccount() throws Exception {
        signUp(issueAccountCode(storeId, owner, studentId), "minjun01").andExpect(status().isCreated());

        getAs(owner, academyUrl(storeId, studentId) + "/account")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.loginId").value("minjun01"))
                .andExpect(jsonPath("$.account.origin").value("SELF"))
                .andExpect(jsonPath("$.account.status").value("ACTIVE"))
                .andExpect(jsonPath("$.activeCode").doesNotExist());
    }

    @Test
    void temporaryPasswordForAStudentMadeAccount() throws Exception {
        signUp(issueAccountCode(storeId, owner, studentId), "minjun01").andExpect(status().isCreated());
        String oldToken = accessToken("minjun01", PASSWORD);

        String body = postAs(owner, academyUrl(storeId, studentId) + "/account/password-reset")
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse().getContentAsString();
        String temporary = JsonPath.read(body, "$.temporaryPassword");

        assertThat(temporary).hasSize(12).matches("[A-Za-z0-9]+");
        loginWith("minjun01", temporary).andExpect(status().isOk());
        loginWith("minjun01", PASSWORD).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A011"));
    }

    @Test
    void guardianMadeAccountIsResetByTheGuardianNotTheAcademy() throws Exception {
        setBirthDate(studentId, null);
        Long guardian = linkedGuardian(storeId, owner, studentId);
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());

        postAs(owner, academyUrl(storeId, studentId) + "/account/password-reset")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("L004"));
        loginWith("minjun01", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void managerUnlinksEitherKindOfAccount() throws Exception {
        signUp(issueAccountCode(storeId, owner, studentId), "minjun01").andExpect(status().isCreated());
        Long self = accountUserId(studentId);
        deleteAs(owner, academyUrl(storeId, studentId) + "/account").andExpect(status().isNoContent());

        Long younger = registerStudentId(storeId, owner, "김서연");
        Long guardian = linkedGuardian(storeId, owner, younger);
        guardianCreate(guardian, younger, "seoyeon01").andExpect(status().isCreated());
        Long byGuardian = accountUserId(younger);
        deleteAs(owner, academyUrl(storeId, younger) + "/account").andExpect(status().isNoContent());

        for (Long account : new Long[]{self, byGuardian}) {
            assertThat(jdbcTemplate.queryForMap("SELECT login_id, status FROM users WHERE id = ?", account))
                    .containsEntry("login_id", null)
                    .containsEntry("status", "WITHDRAWN");
        }
        assertThat(accountUserId(studentId)).isNull();
        assertThat(accountUserId(younger)).isNull();
        loginWith("minjun01", PASSWORD).andExpect(status().isUnauthorized());
        deleteAs(owner, academyUrl(storeId, studentId) + "/account")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("L006"));
    }

    @Test
    void onlyManagersOfThisAcademy() throws Exception {
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);
        issueAccountCodeAs(teacher, storeId, studentId).andExpect(status().isForbidden());
        getAs(teacher, academyUrl(storeId, studentId) + "/account").andExpect(status().isForbidden());

        Long otherOwner = createUser();
        Long otherStore = createAcademy(otherOwner);
        issueAccountCodeAs(otherOwner, otherStore, studentId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E001"));
        deleteAs(otherOwner, academyUrl(otherStore, studentId) + "/account").andExpect(status().isNotFound());
    }

    @Test
    void leavingRevokesTheOpenCode() throws Exception {
        String code = issueAccountCode(storeId, owner, studentId);

        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/leave").andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT revoked_at IS NOT NULL FROM student_account_link_codes WHERE student_id = ?",
                Boolean.class, studentId)).isTrue();
        signUp(code, "minjun01").andExpect(jsonPath("$.code").value("L001"));
    }
}
