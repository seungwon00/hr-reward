package com.seungwon.hrreward.studentpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학생 월 마감 (설계 academy.md 5.4): 끝난 달만, 요약 스냅샷, 개근 적립, 마감 후 수정 E010, 취소 → 개근 취소.
// 3/30(화)에 반을 만들어 3월 회차는 3/30 하루. 민준은 출석(개근), 서연은 결석
class StudentClosingTest extends StudentPointApiTestSupport {

    private Long owner;
    private Long storeId;
    private Pupil minjun;
    private Pupil seoyeon;
    private Long visitId;

    @BeforeEach
    void setUpMonth() throws Exception {
        now("2027-03-30T10:00:00");
        owner = createUser();
        storeId = createAcademy(owner);
        Long classId = createClassOn(storeId, owner, "수학", 2);
        minjun = registerPupil(storeId, owner, "김민준", classId);
        seoyeon = registerPupil(storeId, owner, "이서연", classId);
        String tablet = pairedDevice(storeId, owner);
        createRule(storeId, owner, """
                {"name":"개근","metric":"PERFECT_MONTH","points":300}
                """);
        now("2027-03-30T14:55:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        now("2027-03-30T16:05:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        visitId = jdbcTemplate.queryForObject("SELECT id FROM student_visits WHERE student_id = ?", Long.class,
                minjun.studentId());
        now("2027-04-01T09:00:00");
    }

    @Test
    void onlyEndedMonthsCanBeClosed() throws Exception {
        postAs(owner, closingUrl("2027-04")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E011"));
    }

    @Test
    void closingSnapshotsTheMonthAndAwardsPerfectAttendance() throws Exception {
        postAs(owner, closingUrl("2027-03"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.month").value("2027-03"))
                .andExpect(jsonPath("$.summaries", hasSize(2)));
        getAs(owner, closingUrl("2027-03"))
                .andExpect(jsonPath("$.summaries[0].name").value("김민준"))
                .andExpect(jsonPath("$.summaries[0].sessionCount").value(1))
                .andExpect(jsonPath("$.summaries[0].attendedCount").value(1))
                .andExpect(jsonPath("$.summaries[0].attendanceDays").value(1))
                .andExpect(jsonPath("$.summaries[0].perfect").value(true))
                .andExpect(jsonPath("$.summaries[1].name").value("이서연"))
                .andExpect(jsonPath("$.summaries[1].absentCount").value(1))
                .andExpect(jsonPath("$.summaries[1].perfect").value(false));

        assertThat(balance(minjun.studentId())).isEqualTo(300);
        assertThat(balance(seoyeon.studentId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT ref_type FROM student_point_ledger WHERE student_id = ?", String.class, minjun.studentId()))
                .isEqualTo("STUDENT_CLOSING");
    }

    @Test
    void closedMonthCannotBeChanged() throws Exception {
        postAs(owner, closingUrl("2027-03")).andExpect(status().isCreated());

        postAs(owner, base(storeId) + "/student-visits/" + visitId + "/void")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E010"));
        patchAs(owner, base(storeId) + "/student-visits/" + visitId,
                "{\"checkInAt\":\"2027-03-30T15:20:00\",\"checkOutAt\":\"2027-03-30T16:05:00\"}")
                .andExpect(jsonPath("$.code").value("E010"));
        postAs(owner, base(storeId) + "/student-visits", """
                {"studentId":%d,"checkInAt":"2027-03-30T15:00:00","checkOutAt":"2027-03-30T16:00:00"}
                """.formatted(seoyeon.studentId())).andExpect(jsonPath("$.code").value("E010"));
        putAs(owner, base(storeId) + "/student-session-marks", """
                {"studentId":%d,"scheduleId":%d,"date":"2027-03-30","type":"EXCUSED"}
                """.formatted(seoyeon.studentId(), scheduleId())).andExpect(jsonPath("$.code").value("E010"));
        // 4월은 그대로 고칠 수 있다
        postAs(owner, base(storeId) + "/student-visits", """
                {"studentId":%d,"checkInAt":"2027-04-01T08:00:00","checkOutAt":"2027-04-01T08:30:00"}
                """.formatted(seoyeon.studentId())).andExpect(status().isCreated());
    }

    @Test
    void cancellingReversesThePerfectAwardAndAllowsChangesAgain() throws Exception {
        postAs(owner, closingUrl("2027-03")).andExpect(status().isCreated());
        postAs(owner, closingUrl("2027-03")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K003"));

        deleteAs(owner, closingUrl("2027-03")).andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledAt").value("2027-04-01T09:00:00"));
        assertThat(balance(minjun.studentId())).isZero().isEqualTo(ledgerSum(minjun.studentId()));
        assertThat(ledgerRows(minjun.studentId(), "REVERSAL")).isEqualTo(1);
        getAs(owner, closingUrl("2027-03")).andExpect(status().isNotFound());

        postAs(owner, base(storeId) + "/student-visits/" + visitId + "/void").andExpect(status().isOk());

        // 다시 마감: 이번엔 민준도 결석이라 개근 없음
        postAs(owner, closingUrl("2027-03")).andExpect(status().isCreated());
        assertThat(balance(minjun.studentId())).isZero();
        getAs(owner, base(storeId) + "/student-closings").andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void reClosingAfterCancelAwardsAgainWithANewKey() throws Exception {
        postAs(owner, closingUrl("2027-03")).andExpect(status().isCreated());
        deleteAs(owner, closingUrl("2027-03")).andExpect(status().isOk());

        postAs(owner, closingUrl("2027-03")).andExpect(status().isCreated());

        assertThat(balance(minjun.studentId())).isEqualTo(300).isEqualTo(ledgerSum(minjun.studentId()));
    }

    @Test
    void teachersCannotClose() throws Exception {
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);

        postAs(teacher, closingUrl("2027-03")).andExpect(status().isForbidden());
    }

    private Long scheduleId() throws Exception {
        String body = getAs(owner, studentsUrl(storeId) + "/" + seoyeon.studentId() + "/attendance?month=2027-03")
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.sessions[0].scheduleId")).longValue();
    }

    private String closingUrl(String month) {
        return base(storeId) + "/student-closings/" + month;
    }
}
