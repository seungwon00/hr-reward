package com.seungwon.hrreward.student.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.student.AcademyApiTestSupport;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentControllerTest extends AcademyApiTestSupport {

    @Test
    void registeringRecordsPaperConsentActivatesAndShowsThePinOnce() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "초등 수학 A");

        String body = postAs(owner, studentsUrl(storeId), studentJson("김민수", "[" + classId + "]"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.student.status").value("ACTIVE"))
                .andExpect(jsonPath("$.student.classes[0].name").value("초등 수학 A"))
                .andExpect(jsonPath("$.pin").value(org.hamcrest.Matchers.matchesPattern("\\d{4}")))
                .andReturn().getResponse().getContentAsString();
        String pin = JsonPath.read(body, "$.pin");
        Long studentId = ((Number) JsonPath.read(body, "$.student.studentId")).longValue();

        // PIN 원문은 저장하지 않는다 (HMAC 64자만)
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT pin_hmac, pin_key_version FROM students WHERE id = ?",
                studentId);
        assertThat((String) row.get("pin_hmac")).hasSize(64).doesNotContain(pin);
        // 조회 응답에는 PIN이 없다
        getAs(owner, studentsUrl(storeId) + "/" + studentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.pin").doesNotExist())
                .andExpect(jsonPath("$.consents", hasSize(1)))
                .andExpect(jsonPath("$.consents[0].kind").value("GRANT"))
                .andExpect(jsonPath("$.consents[0].method").value("PAPER"))
                .andExpect(jsonPath("$.consents[0].consentVersion").value("2026-12-v3"))
                .andExpect(jsonPath("$.consents[0].guardianName").value("김보호"))
                .andExpect(jsonPath("$.consents[0].evidenceNote").value("수강신청서 철"));
    }

    @Test
    void registrationWithoutConsentConfirmationIsRejected() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);

        postAs(owner, studentsUrl(storeId), """
                {"name":"김민수","grade":"E3","consent":{"received":false,"guardianName":"김보호"}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        postAs(owner, studentsUrl(storeId), "{\"name\":\"김민수\",\"grade\":\"E3\"}")
                .andExpect(status().isBadRequest());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM students", Integer.class)).isZero();
    }

    @Test
    void reissuingReplacesThePinAndTheOldOneStopsMatching() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민수");
        String before = hmacOf(studentId);

        String body = postAs(owner, studentsUrl(storeId) + "/" + studentId + "/pin")
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();

        assertThat((String) JsonPath.read(body, "$.pin")).matches("\\d{4}");
        assertThat(hmacOf(studentId)).isNotEqualTo(before);
    }

    @Test
    void sixDigitSettingIssuesSixDigitPins() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        putAs(owner, "/api/v1/stores/" + storeId + "/academy-settings", """
                {"studentLateGraceMinutes":5,"studentEarlyLeaveGraceMinutes":5,"pinLength":6,
                 "kioskShowPoints":true,"retentionDaysAfterLeave":365}
                """).andExpect(status().isOk());

        assertThat((String) JsonPath.read(registerStudent(storeId, owner, "김민수"), "$.pin")).matches("\\d{6}");
    }

    @Test
    void leavingEndsClassesClearsThePinAndKeepsForTheRetentionPeriod() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "A반");
        String body = postAs(owner, studentsUrl(storeId), studentJson("김민수", "[" + classId + "]"))
                .andReturn().getResponse().getContentAsString();
        Long studentId = ((Number) JsonPath.read(body, "$.student.studentId")).longValue();

        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/leave")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LEFT"))
                .andExpect(jsonPath("$.purgeAfter").value("2028-03-01"));

        assertThat(hmacOf(studentId)).isNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT end_date FROM class_enrollments WHERE student_id = ?", String.class, studentId))
                .isEqualTo(TODAY);
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/pin")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E003"));
        // 목록 기본값은 수강 중만
        getAs(owner, studentsUrl(storeId)).andExpect(jsonPath("$", hasSize(0)));
        getAs(owner, studentsUrl(storeId) + "?status=LEFT").andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void studentsPastTheirPurgeDateAreHiddenAndOnlyCounted() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long withdrawn = registerStudentId(storeId, owner, "김철회");
        registerStudentId(storeId, owner, "이수강");
        postAs(owner, studentsUrl(storeId) + "/" + withdrawn + "/consents/withdraw", "{\"guardianName\":\"김보호\"}")
                .andExpect(status().isOk());

        // 파기 예정일(당일)까지는 그대로 보인다
        getAs(owner, studentsUrl(storeId) + "?status=CONSENT_WITHDRAWN").andExpect(jsonPath("$", hasSize(1)));
        getAs(owner, studentsUrl(storeId) + "/purge-pending").andExpect(jsonPath("$.count").value(0));

        // 다음 날: 배치가 꺼져 있어 행이 남았어도 목록·상세에서 빠지고 수만 안내한다 (이름은 주지 않는다)
        now("2027-03-03T10:00:00");
        getAs(owner, studentsUrl(storeId) + "?status=CONSENT_WITHDRAWN").andExpect(jsonPath("$", hasSize(0)));
        getAs(owner, studentsUrl(storeId) + "/" + withdrawn)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
        getAs(owner, studentsUrl(storeId) + "/purge-pending")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.length()").value(1));
        getAs(owner, studentsUrl(storeId)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void withdrawingConsentStopsUseImmediatelyAndIsRecorded() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민수");
        String url = studentsUrl(storeId) + "/" + studentId + "/consents/withdraw";

        postAs(owner, url, "{\"guardianName\":\"김보호\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.status").value("CONSENT_WITHDRAWN"))
                .andExpect(jsonPath("$.student.purgeAfter").value(TODAY))
                .andExpect(jsonPath("$.consents[1].kind").value("WITHDRAW"));

        assertThat(hmacOf(studentId)).isNull();
        postAs(owner, url, "{\"guardianName\":\"김보호\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("N002"));
    }

    @Test
    void listFiltersByClassAndName() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "A반");
        postAs(owner, studentsUrl(storeId), studentJson("김민수", "[" + classId + "]")).andExpect(status().isCreated());
        registerStudent(storeId, owner, "박서연");

        getAs(owner, studentsUrl(storeId)).andExpect(jsonPath("$", hasSize(2)));
        getAs(owner, studentsUrl(storeId) + "?classId=" + classId)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("김민수"));
        getAs(owner, studentsUrl(storeId) + "?q=서연")
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("박서연"));
    }

    @Test
    void anotherAcademysStudentIsNotFound() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long other = createUser();
        Long otherStore = createAcademy(other);
        Long otherStudent = registerStudentId(otherStore, other, "남의 학생");

        getAs(owner, studentsUrl(storeId) + "/" + otherStudent)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E001"));
    }

    // ---------------- 학년 확장·생년월일·소속 반 (설계 academy.md 15장) ----------------

    @Test
    void birthDateAgeAndGroupAreSavedForManagers() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long groupId = groupId(storeId, owner, "유치부");

        String body = postAs(owner, studentsUrl(storeId), """
                {"name":"김하윤","grade":"KINDER_7","birthDate":"2020-03-03","groupId":%d,
                 "consent":{"received":true,"guardianName":"김보호"}}
                """.formatted(groupId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.student.grade").value("KINDER_7"))
                .andExpect(jsonPath("$.student.birthDate").value("2020-03-03"))
                // 오늘(2027-03-02)은 7번째 생일 전날
                .andExpect(jsonPath("$.student.age").value(6))
                .andExpect(jsonPath("$.student.group.name").value("유치부"))
                .andReturn().getResponse().getContentAsString();
        Long studentId = ((Number) JsonPath.read(body, "$.student.studentId")).longValue();

        // 수정: 생년월일·소속 반을 비울 수 있다
        patchAs(owner, studentsUrl(storeId) + "/" + studentId, "{\"name\":\"김하윤\",\"grade\":\"E1\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").value("E1"))
                .andExpect(jsonPath("$.birthDate").doesNotExist())
                .andExpect(jsonPath("$.age").doesNotExist())
                .andExpect(jsonPath("$.group").doesNotExist());
    }

    @Test
    void futureBirthDatesAndClosedGroupsAreRejected() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민수");
        Long groupId = groupId(storeId, owner, "초등부");
        postAs(owner, "/api/v1/stores/" + storeId + "/student-groups/" + groupId + "/close")
                .andExpect(status().isNoContent());

        patchAs(owner, studentsUrl(storeId) + "/" + studentId,
                "{\"name\":\"김민수\",\"grade\":\"E3\",\"birthDate\":\"" + TODAY + "\"}")
                .andExpect(status().isBadRequest());
        patchAs(owner, studentsUrl(storeId) + "/" + studentId,
                "{\"name\":\"김민수\",\"grade\":\"E3\",\"groupId\":" + groupId + "}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E023"));
    }

    @Test
    void listFiltersByGroup() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long groupId = groupId(storeId, owner, "초등부");
        Long minsu = registerStudentId(storeId, owner, "김민수");
        registerStudent(storeId, owner, "박서연");
        patchAs(owner, studentsUrl(storeId) + "/" + minsu,
                "{\"name\":\"김민수\",\"grade\":\"E3\",\"groupId\":" + groupId + "}")
                .andExpect(status().isOk());

        getAs(owner, studentsUrl(storeId) + "?groupId=" + groupId)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("김민수"))
                .andExpect(jsonPath("$[0].group.groupId").value(groupId));
    }

    @Test
    void withdrawingConsentErasesTheBirthDate() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민수");
        patchAs(owner, studentsUrl(storeId) + "/" + studentId,
                "{\"name\":\"김민수\",\"grade\":\"E3\",\"birthDate\":\"2019-05-01\"}")
                .andExpect(status().isOk());

        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/consents/withdraw", "{\"guardianName\":\"김보호\"}")
                .andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject("SELECT birth_date FROM students WHERE id = ?", String.class, studentId))
                .isNull();
    }

    @Test
    void studentsConsentedOnTheV1FormCannotGetABirthDateUntilANewConsentIsRecorded() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민수");
        // 생년월일 항목이 없던 v1 동의서로 받은 학생
        jdbcTemplate.update("UPDATE student_consents SET consent_version = '2026-12-v1' WHERE student_id = ?", studentId);
        String withBirthDate = "{\"name\":\"김민수\",\"grade\":\"E3\",\"birthDate\":\"2019-05-01\"}";

        getAs(owner, studentsUrl(storeId) + "/" + studentId).andExpect(jsonPath("$.birthDateConsented").value(false));
        patchAs(owner, studentsUrl(storeId) + "/" + studentId, withBirthDate)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("E025"))
                .andExpect(jsonPath("$.message").value("새 동의서를 받은 뒤 입력할 수 있어요."));
        // 생년월일 없이 다른 정보는 고칠 수 있다
        patchAs(owner, studentsUrl(storeId) + "/" + studentId, "{\"name\":\"김민수\",\"grade\":\"E4\"}")
                .andExpect(status().isOk());

        // 새 동의서(지금 문안)를 받아 동의를 다시 기록하면 입력할 수 있다
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/consents",
                "{\"received\":true,\"guardianName\":\"김보호\",\"evidenceNote\":\"새 동의서\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consents", hasSize(2)))
                .andExpect(jsonPath("$.consents[1].kind").value("GRANT"))
                .andExpect(jsonPath("$.consents[1].consentVersion").value("2026-12-v3"))
                .andExpect(jsonPath("$.birthDateConsented").value(true));
        patchAs(owner, studentsUrl(storeId) + "/" + studentId, withBirthDate)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthDate").value("2019-05-01"));
    }

    @Test
    void aV2ConsentStillAllowsTheBirthDateAfterV3() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민수");
        // v3 전에 v2 동의서로 받은 학생: 다시 동의를 받지 않아도 그대로 유효
        jdbcTemplate.update("UPDATE student_consents SET consent_version = '2026-12-v2' WHERE student_id = ?", studentId);

        getAs(owner, studentsUrl(storeId) + "/" + studentId).andExpect(jsonPath("$.birthDateConsented").value(true));
        patchAs(owner, studentsUrl(storeId) + "/" + studentId,
                "{\"name\":\"김민수\",\"grade\":\"E3\",\"birthDate\":\"2019-05-01\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthDate").value("2019-05-01"));
    }

    @Test
    void newRegistrationsRecordTheCurrentFormSoTheBirthDateIsAllowed() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);

        String body = postAs(owner, studentsUrl(storeId), """
                {"name":"김하윤","grade":"E1","birthDate":"2019-05-01",
                 "consent":{"received":true,"guardianName":"김보호"}}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.student.birthDate").value("2019-05-01"))
                .andReturn().getResponse().getContentAsString();
        Long studentId = ((Number) JsonPath.read(body, "$.student.studentId")).longValue();

        getAs(owner, studentsUrl(storeId) + "/" + studentId)
                .andExpect(jsonPath("$.birthDateConsented").value(true))
                .andExpect(jsonPath("$.consents[0].consentVersion").value("2026-12-v3"));
    }

    @Test
    void reRecordingConsentNeedsTheReceivedCheckAndAnActiveStudent() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민수");
        String url = studentsUrl(storeId) + "/" + studentId + "/consents";

        postAs(owner, url, "{\"received\":false,\"guardianName\":\"김보호\"}").andExpect(status().isBadRequest());
        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/leave").andExpect(status().isOk());
        postAs(owner, url, "{\"received\":true,\"guardianName\":\"김보호\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E003"));
    }

    private Long groupId(Long storeId, Long managerId, String name) throws Exception {
        String body = postAs(managerId, "/api/v1/stores/" + storeId + "/student-groups", "{\"name\":\"" + name + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.groupId")).longValue();
    }

    private String hmacOf(Long studentId) {
        return jdbcTemplate.queryForObject("SELECT pin_hmac FROM students WHERE id = ?", String.class, studentId);
    }
}
