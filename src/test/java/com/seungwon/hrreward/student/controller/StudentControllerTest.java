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
                .andExpect(jsonPath("$.consents[0].consentVersion").value("2026-12-v1"))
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

    private String hmacOf(Long studentId) {
        return jdbcTemplate.queryForObject("SELECT pin_hmac FROM students WHERE id = ?", String.class, studentId);
    }
}
