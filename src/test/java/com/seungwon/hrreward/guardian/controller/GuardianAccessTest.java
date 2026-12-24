package com.seungwon.hrreward.guardian.controller;

import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보호자 권한 (설계 4.3): 연결된 자녀만, 실패는 404(G003)로 존재를 숨긴다. 퇴원한 자녀는 보관 기간 중 조회,
// 동의를 철회한 자녀는 목록에 상태·파기 예정일만. 학부모는 매장 소속이 아니라 @storeAuth를 통과하지 않는다.
// 같은 계정이 강사이면서 학부모여도 두 권한은 섞이지 않는다. 생년월일은 보호자에게도 내려 주지 않는다
class GuardianAccessTest extends GuardianApiTestSupport {

    private static final String[] DETAIL_PATHS = {"/attendance?month=2027-03", "/points", "/coupons", "/consent-form"};

    private Long owner;
    private Long storeId;
    private Long minjun;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        minjun = registerStudentId(storeId, owner, "김민준");
    }

    @Test
    void linkedGuardianSeesOnlyTheirChild() throws Exception {
        Long seoyeon = registerStudentId(storeId, owner, "이서연");
        Long guardian = linkedGuardian(storeId, owner, minjun);

        getAs(guardian, GUARDIAN + "/children")
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].studentId").value(minjun))
                .andExpect(jsonPath("$[0].pointBalance").value(0))
                .andExpect(jsonPath("$[0].today.inAcademy").value(false))
                .andExpect(jsonPath("$[0].purgeAfter").value(nullValue()));
        for (String path : DETAIL_PATHS) {
            getAs(guardian, childUrl(minjun) + path).andExpect(status().isOk());
            getAs(guardian, childUrl(seoyeon) + path)
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G003"));
            getAs(guardian, childUrl(999_999L) + path)
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G003"));
        }
    }

    @Test
    void notLinkedOrUnlinkedGuardianGets404() throws Exception {
        Long stranger = createUser();
        for (String path : DETAIL_PATHS) {
            getAs(stranger, childUrl(minjun) + path).andExpect(status().isNotFound());
        }

        Long guardian = linkedGuardian(storeId, owner, minjun);
        deleteAs(guardian, childUrl(minjun)).andExpect(status().isNoContent());

        getAs(guardian, GUARDIAN + "/children").andExpect(jsonPath("$", hasSize(0)));
        for (String path : DETAIL_PATHS) {
            getAs(guardian, childUrl(minjun) + path)
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G003"));
        }
        deleteAs(guardian, childUrl(minjun)).andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("SELECT revoke_source FROM guardian_links WHERE user_id = ?",
                String.class, guardian)).isEqualTo("GUARDIAN");
    }

    @Test
    void aChildWhoLeftStaysVisibleDuringRetention() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, minjun);
        postAs(owner, studentsUrl(storeId) + "/" + minjun + "/leave").andExpect(status().isOk());

        getAs(guardian, GUARDIAN + "/children")
                .andExpect(jsonPath("$[0].status").value("LEFT"))
                .andExpect(jsonPath("$[0].today").value(nullValue()))
                .andExpect(jsonPath("$[0].pointBalance").value(0));
        for (String path : DETAIL_PATHS) {
            getAs(guardian, childUrl(minjun) + path).andExpect(status().isOk());
        }
    }

    // 파기 배치가 꺼져 있어도 보관 기간이 지나면 이미 파기된 것으로 본다: 파기 예정일 당일까지 200, 다음 날 404
    @Test
    void aChildWhoLeftIsHiddenOnceRetentionEnds() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, minjun);
        postAs(owner, studentsUrl(storeId) + "/" + minjun + "/leave").andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("SELECT purge_after FROM students WHERE id = ?", String.class, minjun))
                .isEqualTo("2028-03-01"); // 퇴원일 + 365일

        now("2028-03-01T23:59:00");
        for (String path : DETAIL_PATHS) {
            getAs(guardian, childUrl(minjun) + path).andExpect(status().isOk());
        }
        getAs(guardian, GUARDIAN + "/children").andExpect(jsonPath("$", hasSize(1)));

        now("2028-03-02T00:00:00");
        for (String path : DETAIL_PATHS) {
            getAs(guardian, childUrl(minjun) + path)
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G003"));
        }
        getAs(guardian, GUARDIAN + "/children").andExpect(jsonPath("$", hasSize(0)));
        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(0))).andExpect(jsonPath("$.unreadCount").value(0));
        // 연결 해제는 여전히 할 수 있다
        deleteAs(guardian, childUrl(minjun)).andExpect(status().isNoContent());
    }

    @Test
    void aWithdrawnChildDisappearsAfterThePurgeDate() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, minjun);
        postAs(owner, studentsUrl(storeId) + "/" + minjun + "/consents/withdraw", "{\"guardianName\":\"김보호\"}")
                .andExpect(status().isOk());
        getAs(guardian, GUARDIAN + "/children").andExpect(jsonPath("$", hasSize(1)));

        now("2027-03-03T00:00:00");
        getAs(guardian, GUARDIAN + "/children").andExpect(jsonPath("$", hasSize(0)));
        getAs(guardian, GUARDIAN + "/feed").andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void aWithdrawnChildShowsOnlyStatusAndPurgeDate() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, minjun);
        postAs(owner, studentsUrl(storeId) + "/" + minjun + "/consents/withdraw", "{\"guardianName\":\"김보호\"}")
                .andExpect(status().isOk());

        getAs(guardian, GUARDIAN + "/children")
                .andExpect(jsonPath("$[0].name").value("김민준"))
                .andExpect(jsonPath("$[0].status").value("CONSENT_WITHDRAWN"))
                .andExpect(jsonPath("$[0].purgeAfter").value(TODAY)) // 학원 서면 철회는 당일
                .andExpect(jsonPath("$[0].pointBalance").value(nullValue()))
                .andExpect(jsonPath("$[0].today").value(nullValue()));
        for (String path : DETAIL_PATHS) {
            getAs(guardian, childUrl(minjun) + path)
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G003"));
        }
        deleteAs(guardian, childUrl(minjun)).andExpect(status().isNoContent());
    }

    @Test
    void unverifiedAccountsGetA008() throws Exception {
        Long unverified = createUnverifiedUser();

        getAs(unverified, GUARDIAN + "/children")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("A008"));
        linkWith(unverified, "ABCDEFGH23")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("A008"));
    }

    @Test
    void aGuardianIsNotAStoreMember() throws Exception {
        Long guardian = linkedGuardian(storeId, owner, minjun);

        getAs(guardian, studentsUrl(storeId)).andExpect(status().isForbidden());
        getAs(guardian, studentsUrl(storeId) + "/" + minjun + "/attendance?month=2027-03")
                .andExpect(status().isForbidden());
        getAs(guardian, base(storeId) + "/student-attendance/today").andExpect(status().isForbidden());
        getAs(guardian, base(storeId) + "/students/" + minjun + "/points").andExpect(status().isForbidden());
        getAs(guardian, membersUrl(storeId)).andExpect(status().isForbidden());
    }

    @Test
    void teacherAndGuardianRolesOfTheSameAccountStayApart() throws Exception {
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);
        Long classId = createTuesdayClass(storeId, owner, "수학", memberIdOf(storeId, teacher), "15:00", "16:00");
        Long pupil = registerPupil(storeId, owner, "이서연", classId).studentId(); // 이 강사의 수업 학생
        linkWithCode(teacher, minjun);                                           // 이 강사의 자녀 (수업 없음)

        // 강사 권한: 담당 수업 학생은 보이고, 자기 자녀라도 담당이 아니면 404
        getAs(teacher, studentsUrl(storeId) + "/" + pupil + "/attendance?month=2027-03").andExpect(status().isOk());
        getAs(teacher, studentsUrl(storeId) + "/" + minjun + "/attendance?month=2027-03")
                .andExpect(status().isNotFound());
        getAs(teacher, studentsUrl(storeId)).andExpect(status().isForbidden());
        // 보호자 권한: 자기 자녀만. 담당 수업 학생은 보호자 API로 볼 수 없다
        getAs(teacher, childUrl(minjun) + "/attendance?month=2027-03").andExpect(status().isOk());
        getAs(teacher, childUrl(pupil) + "/attendance?month=2027-03")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G003"));
        getAs(teacher, GUARDIAN + "/children").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].studentId").value(minjun));
    }

    @Test
    void birthDateIsNeverSentToGuardians() throws Exception {
        patchAs(owner, studentsUrl(storeId) + "/" + minjun,
                "{\"name\":\"김민준\",\"grade\":\"E3\",\"birthDate\":\"2018-05-10\"}").andExpect(status().isOk());
        Long guardian = linkedGuardian(storeId, owner, minjun);

        for (String url : new String[]{GUARDIAN + "/children", childUrl(minjun) + "/attendance?month=2027-03",
                childUrl(minjun) + "/points", childUrl(minjun) + "/consent-form", GUARDIAN + "/feed"}) {
            String body = getAs(guardian, url).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString();
            assertThat(body).doesNotContain("birthDate").doesNotContain("2018-05-10").doesNotContain("\"age\"");
        }
    }

    private void linkWithCode(Long user, Long studentId) throws Exception {
        linkWith(user, issueLinkCode(storeId, owner, studentId)).andExpect(status().isCreated());
    }
}
