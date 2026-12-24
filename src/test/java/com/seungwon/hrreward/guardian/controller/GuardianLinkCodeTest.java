package com.seungwon.hrreward.guardian.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보호자 연결 코드 (설계 3.6·7.3): 발급(MANAGER, 1회 표시·해시 저장), 연결, 1회용·7일·폐기, 실패 응답 동일(G001),
// 학생당 미사용 1개, 활성 연결 4명(G004), 이미 연결(G002), 퇴원·철회 시 코드 폐기, 원장 화면 목록·해제
@ExtendWith(OutputCaptureExtension.class)
class GuardianLinkCodeTest extends GuardianApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long studentId;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        studentId = registerStudentId(storeId, owner, "김민준");
    }

    @Test
    void managerIssuesACodeShownOnceAndOnlyItsHashIsStored() throws Exception {
        String body = issueLinkCodeAs(owner, storeId, studentId)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.expiresAt").value("2027-03-09T10:00:00"))
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(body, "$.code");

        assertThat(code).hasSize(10);
        assertThat(jdbcTemplate.queryForObject("SELECT code_hash FROM student_link_codes WHERE student_id = ?",
                String.class, studentId)).isEqualTo(SecureTokens.sha256(code));
        getAs(owner, guardiansUrl(storeId, studentId))
                .andExpect(jsonPath("$.guardians", hasSize(0)))
                .andExpect(jsonPath("$.activeCode.expiresAt").value("2027-03-09T10:00:00"))
                .andExpect(jsonPath("$.activeCode.expired").value(false))
                .andExpect(jsonPath("$.activeCode.code").doesNotExist());
    }

    @Test
    void guardianLinksWithTheCodeAndTheManagerSeesWho() throws Exception {
        String code = issueLinkCode(storeId, owner, studentId);
        Long guardian = createUser();

        // 하이픈·소문자로 입력해도 된다
        String typed = (code.substring(0, 5) + "-" + code.substring(5)).toLowerCase(Locale.ROOT);
        linkWith(guardian, typed)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentId").value(studentId))
                .andExpect(jsonPath("$.name").value("김민준"))
                .andExpect(jsonPath("$.academyName").value("한빛학원"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        getAs(owner, guardiansUrl(storeId, studentId))
                .andExpect(jsonPath("$.guardians", hasSize(1)))
                .andExpect(jsonPath("$.guardians[0].email").value(endsWith("@test.com")))
                .andExpect(jsonPath("$.guardians[0].name").exists())
                .andExpect(jsonPath("$.guardians[0].linkedAt").value("2027-03-02T10:00:00"))
                .andExpect(jsonPath("$.activeCode").value(nullValue()));
    }

    @Test
    void unknownExpiredUsedAndRevokedCodesFailTheSameWay() throws Exception {
        String used = issueLinkCode(storeId, owner, studentId);
        linkWith(createUser(), used).andExpect(status().isCreated());
        String revoked = issueLinkCode(storeId, owner, studentId);
        deleteAs(owner, studentsUrl(storeId) + "/" + studentId + "/link-codes/active")
                .andExpect(status().isNoContent());
        String expired = issueLinkCode(storeId, owner, studentId);
        now("2027-03-09T10:00:00");

        Long guardian = createUser();
        String unknownBody = linkWith(guardian, "ABCDEFGH23")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"))
                .andReturn().getResponse().getContentAsString();
        for (String code : new String[]{used, revoked, expired, "SHORT"}) {
            assertThat(linkWith(guardian, code).andExpect(status().isBadRequest())
                    .andReturn().getResponse().getContentAsString()).isEqualTo(unknownBody);
        }
    }

    @Test
    void issuingAgainRevokesThePreviousUnusedCode() throws Exception {
        String first = issueLinkCode(storeId, owner, studentId);
        String second = issueLinkCode(storeId, owner, studentId);

        linkWith(createUser(), first).andExpect(jsonPath("$.code").value("G001"));
        linkWith(createUser(), second).andExpect(status().isCreated());
    }

    @Test
    void anAlreadyLinkedGuardianGetsG002AndTheCodeStaysForSomeoneElse() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, studentId);
        String code = issueLinkCode(storeId, owner, studentId);

        linkWith(guardian, code).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("G002"));
        linkWith(createUser(), code).andExpect(status().isCreated());
    }

    @Test
    void atMostFourGuardiansPerStudent() throws Exception {
        for (int i = 0; i < 3; i++) {
            linkedGuardian(storeId, owner, studentId);
        }
        String fourth = issueLinkCode(storeId, owner, studentId);
        // 코드를 쓰기 전에 다른 경로로 4번째 연결이 생겼다 (DB에 직접)
        jdbcTemplate.update("""
                INSERT INTO guardian_links (student_id, user_id, status, linked_at, created_at, updated_at)
                VALUES (?, ?, 'ACTIVE', NOW(6), NOW(6), NOW(6))
                """, studentId, createUser());

        linkWith(createUser(), fourth).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("G004"));
        issueLinkCodeAs(owner, storeId, studentId)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("G004"));
    }

    @Test
    void leavingOrWithdrawingRevokesTheUnusedCodeAndNoNewCodeCanBeIssued() throws Exception {
        String code = issueLinkCode(storeId, owner, studentId);
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/leave").andExpect(status().isOk());

        linkWith(createUser(), code).andExpect(jsonPath("$.code").value("G001"));
        issueLinkCodeAs(owner, storeId, studentId).andExpect(jsonPath("$.code").value("E003"));

        Long other = registerStudentId(storeId, owner, "이서연");
        String otherCode = issueLinkCode(storeId, owner, other);
        postAs(owner, studentsUrl(storeId) + "/" + other + "/consents/withdraw",
                "{\"guardianName\":\"이보호\"}").andExpect(status().isOk());
        linkWith(createUser(), otherCode).andExpect(jsonPath("$.code").value("G001"));
    }

    @Test
    void managerRemovesALinkAndTheGuardianLosesAccess() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, studentId);
        Long linkId = jdbcTemplate.queryForObject("SELECT id FROM guardian_links WHERE user_id = ?", Long.class,
                guardian);

        deleteAs(owner, guardiansUrl(storeId, studentId) + "/" + linkId).andExpect(status().isNoContent());

        getAs(guardian, GUARDIAN + "/children").andExpect(jsonPath("$", hasSize(0)));
        getAs(guardian, childUrl(studentId) + "/points").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("G003"));
        assertThat(jdbcTemplate.queryForObject("SELECT revoked_by FROM guardian_links WHERE id = ?", Long.class,
                linkId)).isEqualTo(owner);
        deleteAs(owner, guardiansUrl(storeId, studentId) + "/" + linkId)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G005"));
    }

    @Test
    void onlyManagersOfThatAcademyManageGuardians() throws Exception {
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);
        issueLinkCodeAs(teacher, storeId, studentId).andExpect(status().isForbidden());
        getAs(teacher, guardiansUrl(storeId, studentId)).andExpect(status().isForbidden());

        Long otherOwner = createUser();
        Long otherAcademy = createAcademy(otherOwner);
        issueLinkCodeAs(otherOwner, storeId, studentId).andExpect(status().isForbidden());
        // 자기 학원 경로로 다른 학원 학생을 가리키면 404
        issueLinkCodeAs(otherOwner, otherAcademy, studentId).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E001"));
    }

    @Test
    void neitherTheLinkCodeNorThePinIsLogged(CapturedOutput output) throws Exception {
        String pin = JsonPath.read(registerStudent(storeId, owner, "박지우"), "$.pin");
        String code = issueLinkCode(storeId, owner, studentId);
        Long guardian = createUser();
        linkWith(guardian, "ABCDEFGH23").andExpect(status().isBadRequest());
        linkWith(guardian, code).andExpect(status().isCreated());
        linkWith(createUser(), code).andExpect(status().isBadRequest());

        assertThat(output.getAll()).doesNotContain(code).doesNotContain("ABCDEFGH23").doesNotContain("pin=" + pin);
    }
}
