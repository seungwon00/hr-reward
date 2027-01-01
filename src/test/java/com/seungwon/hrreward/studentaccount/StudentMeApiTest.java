package com.seungwon.hrreward.studentaccount;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학생 본인 조회 (설계 6.6, 계획 11장): 본문은 보호자가 보는 자녀 정보와 같고, 볼 수 있는 기준도 같다.
// 생년월일·다른 학생 정보는 없다. 볼 수 없으면 404 E001
class StudentMeApiTest extends StudentAccountApiTestSupport {

    private static final String ME = "/api/v1/me/student";
    private static final String[] DETAIL_PATHS = {"/attendance?month=2027-03", "/points", "/coupons"};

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

    private Long selfAccount(String loginId) throws Exception {
        signUp(issueAccountCode(storeId, owner, studentId), loginId).andExpect(status().isCreated());
        return accountUserId(studentId);
    }

    @Test
    void studentSeesOnlyTheirOwnInfoWithoutBirthDate() throws Exception {
        setBirthDate(studentId, LocalDate.of(2010, 7, 15));
        registerStudentId(storeId, owner, "이서연");
        Long account = selfAccount("minjun01");

        String body = getAs(account, ME)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value(studentId))
                .andExpect(jsonPath("$.name").value("김민준"))
                .andExpect(jsonPath("$.storeId").value(storeId))
                .andExpect(jsonPath("$.academyName").isNotEmpty())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.pointBalance").value(0))
                .andExpect(jsonPath("$.today.inAcademy").value(false))
                .andExpect(jsonPath("$.origin").value("SELF"))
                .andExpect(jsonPath("$.manageable").value(true))
                .andExpect(jsonPath("$.birthDate").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("이서연", "2010");
        for (String path : DETAIL_PATHS) {
            assertThat(getAs(account, ME + path).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()).doesNotContain("2010-07-15");
        }
    }

    @Test
    void accountMadeByAGuardianIsNotManageableByTheStudent() throws Exception {
        guardianCreate(guardian, studentId, "minjun01").andExpect(status().isCreated());

        getAs(accountUserId(studentId), ME)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origin").value("GUARDIAN"))
                .andExpect(jsonPath("$.manageable").value(false));
    }

    @Test
    void detailsAreTheSameBodiesTheGuardianSees() throws Exception {
        postAs(owner, base(storeId) + "/students/" + studentId + "/points/adjust", "{\"amount\":30,\"memo\":\"칭찬\"}")
                .andExpect(status().isOk());
        Long item = exchangeItem(storeId, owner, "연필", 10);
        postAs(owner, base(storeId) + "/students/" + studentId + "/exchanges", "{\"itemId\":" + item + "}")
                .andExpect(status().isCreated());
        Long account = selfAccount("minjun01");

        for (String path : DETAIL_PATHS) {
            String mine = getAs(account, ME + path).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            String guardians = getAs(guardian, childUrl(studentId) + path).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(mine).as(path).isEqualTo(guardians);
        }
        getAs(account, ME + "/points").andExpect(jsonPath("$.balance").value(20));
        getAs(account, ME + "/coupons").andExpect(jsonPath("$", hasSize(1)));
        getAs(account, ME).andExpect(jsonPath("$.pointBalance").value(20));
    }

    @Test
    void attendanceDefaultsToThisMonth() throws Exception {
        Long account = selfAccount("minjun01");

        String thisMonth = getAs(account, ME + "/attendance?month=2027-03").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(getAs(account, ME + "/attendance").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).isEqualTo(thisMonth);
    }

    @Test
    void withdrawnConsentHidesEverything() throws Exception {
        Long account = selfAccount("minjun01");
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/consents/withdraw", "{\"guardianName\":\"김보호\"}")
                .andExpect(status().isOk());

        getAs(account, ME).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
        for (String path : DETAIL_PATHS) {
            getAs(account, ME + path).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
        }
    }

    // 보호자와 같이: 퇴원 뒤 파기 예정일 당일까지 200, 다음 날 404 (파기 배치가 아직 안 돌았어도)
    @Test
    void aStudentWhoLeftSeesTheirInfoUntilRetentionEnds() throws Exception {
        Long account = selfAccount("minjun01");
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/leave").andExpect(status().isOk());

        now("2028-03-01T23:59:00");
        getAs(account, ME)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LEFT"))
                .andExpect(jsonPath("$.today").value(nullValue()));
        for (String path : DETAIL_PATHS) {
            getAs(account, ME + path).andExpect(status().isOk());
        }

        now("2028-03-02T00:00:00");
        getAs(account, ME).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
        for (String path : DETAIL_PATHS) {
            getAs(account, ME + path).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
        }
    }

    @Test
    void afterTheAcademyUnlinksTheAccountItsTokenStops() throws Exception {
        selfAccount("minjun01");
        String token = accessToken("minjun01", PASSWORD);
        mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isOk());

        deleteAs(owner, academyUrl(storeId, studentId) + "/account").andExpect(status().isNoContent());

        mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A011"));
    }

    @Test
    void standardAccountsCannotUseStudentApis() throws Exception {
        getAs(guardian, ME).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("C005"));
        for (String path : DETAIL_PATHS) {
            getAs(guardian, ME + path).andExpect(status().isForbidden());
        }
    }
}
