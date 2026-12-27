package com.seungwon.hrreward.studentattendance.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보호자 출석 연락 (보호자 → 학원). 오늘은 2027-03-02(화).
// 수학(담당 강사) 화 15:00~16:00, 영어(담당 없음) 화 17:00~18:00. 민준은 수학, 서연은 수학+영어, 지호는 영어만
class AttendanceNoticeTest extends GuardianApiTestSupport {

    private static final String NEXT_TUESDAY = "2027-03-09";

    private Long owner;
    private Long teacher;
    private Long storeId;
    private Pupil minjun;
    private Pupil seoyeon;
    private Pupil jiho;
    private Long guardian;
    private String tablet;

    @BeforeEach
    void setUpAcademy() throws Exception {
        now(TODAY + "T10:00:00");
        owner = createUser();
        teacher = createUser();
        storeId = createAcademy(owner);
        Long teacherMemberId = addActiveEmployee(storeId, owner, teacher);
        Long mathId = createTuesdayClass(storeId, owner, "수학", teacherMemberId, "15:00", "16:00");
        Long englishId = createTuesdayClass(storeId, owner, "영어", null, "17:00", "18:00");
        minjun = registerPupil(storeId, owner, "김민준", mathId);
        seoyeon = registerPupil(storeId, owner, "이서연", mathId, englishId);
        jiho = registerPupil(storeId, owner, "박지호", englishId);
        guardian = linkedGuardian(storeId, owner, seoyeon.studentId());
        tablet = pairedDevice(storeId, owner);
    }

    private ResultActions send(Long user, Long studentId, String type, String date) throws Exception {
        return postAs(user, childUrl(studentId) + "/attendance-notices",
                "{\"type\":\"%s\",\"date\":\"%s\"}".formatted(type, date));
    }

    private Long sendOk(Long user, Long studentId, String type, String date) throws Exception {
        String body = send(user, studentId, type, date).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.noticeId")).longValue();
    }

    private String noticeUrl(Long noticeId) {
        return base(storeId) + "/attendance-notices/" + noticeId;
    }

    private String monthUrl(Long studentId) {
        return base(storeId) + "/students/" + studentId + "/attendance?month=2027-03";
    }

    @Test
    void absenceConfirmedBecomesExcusedForEverySessionThatDay() throws Exception {
        Long noticeId = sendOk(guardian, seoyeon.studentId(), "ABSENT", TODAY);
        getAs(guardian, childUrl(seoyeon.studentId()) + "/attendance-notices")
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type").value("ABSENT"))
                .andExpect(jsonPath("$[0].date").value(TODAY))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
        // 같은 날 같은 연락은 하나 (처리 전)
        send(guardian, seoyeon.studentId(), "ABSENT", TODAY)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E028"));

        getAs(owner, base(storeId) + "/attendance-notices?date=" + TODAY)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].studentName").value("이서연"));
        now(TODAY + "T11:00:00"); // 피드는 연결한 뒤의 일만 보인다
        postAs(owner, noticeUrl(noticeId) + "/confirm")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));

        // 그날 두 회차(수학·영어) 모두 사유 결석 — 기존 판정 경로
        now(TODAY + "T19:00:00");
        getAs(owner, monthUrl(seoyeon.studentId()))
                .andExpect(jsonPath("$.sessions[?(@.date == '" + TODAY + "')].attendance.status",
                        contains("EXCUSED", "EXCUSED")));
        // 보호자 피드에 처리 결과
        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items[0].type").value("ATTENDANCE_NOTICE"))
                .andExpect(jsonPath("$.items[0].notice.type").value("ABSENT"))
                .andExpect(jsonPath("$.items[0].notice.date").value(TODAY))
                .andExpect(jsonPath("$.items[0].notice.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.unreadCount").value(1));
        // 다시 처리할 수 없고, 보호자가 취소할 수도 없다
        postAs(owner, noticeUrl(noticeId) + "/reject")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E029"));
        postAs(guardian, childUrl(seoyeon.studentId()) + "/attendance-notices/" + noticeId + "/cancel")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E029"));
    }

    @Test
    void lateAndEarlyLeaveKeepTheJudgementAndOnlyRecordTheNotice() throws Exception {
        Long late = sendOk(guardian, seoyeon.studentId(), "LATE", TODAY);
        Long early = sendOk(guardian, seoyeon.studentId(), "EARLY_LEAVE", TODAY);
        postAs(owner, noticeUrl(late) + "/confirm").andExpect(status().isOk());
        postAs(owner, noticeUrl(early) + "/confirm").andExpect(status().isOk());

        // 수학은 20분 늦게 오고(지각) 영어까지 남아 있다: 연락을 확인해도 판정은 방문 기록 그대로 (사유 결석 아님)
        now(TODAY + "T15:20:00");
        tap(tablet, seoyeon.pin()).andExpect(status().isOk());
        now(TODAY + "T19:00:00");
        getAs(owner, monthUrl(seoyeon.studentId()))
                .andExpect(jsonPath("$.sessions[?(@.date == '" + TODAY + "')].attendance.status", contains("LATE", "PRESENT")));
        getAs(owner, base(storeId) + "/students/" + seoyeon.studentId() + "/attendance-notices")
                .andExpect(jsonPath("$[*].status", contains("CONFIRMED", "CONFIRMED")));
        assertMarks(seoyeon.studentId(), 0);
    }

    @Test
    void confirmingDoesNotOverwriteAPresentOverride() throws Exception {
        Long scheduleId = jdbcTemplate.queryForObject(
                "SELECT s.id FROM class_schedules s JOIN classes c ON c.id = s.class_id WHERE c.name = '영어' AND c.store_id = ?",
                Long.class, storeId);
        putAs(owner, base(storeId) + "/student-session-marks", """
                {"studentId":%d,"scheduleId":%d,"date":"%s","type":"PRESENT_OVERRIDE"}
                """.formatted(seoyeon.studentId(), scheduleId, TODAY)).andExpect(status().isOk());
        Long noticeId = sendOk(guardian, seoyeon.studentId(), "ABSENT", TODAY);

        postAs(owner, noticeUrl(noticeId) + "/confirm").andExpect(status().isOk());

        now(TODAY + "T19:00:00");
        getAs(owner, monthUrl(seoyeon.studentId()))
                .andExpect(jsonPath("$.sessions[?(@.date == '" + TODAY + "')].attendance.status",
                        contains("EXCUSED", "PRESENT_OVERRIDE")));
    }

    @Test
    void datesMustBeTodayToThirtyDaysWithAClass() throws Exception {
        send(guardian, seoyeon.studentId(), "ABSENT", "2027-03-01")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E027"));
        send(guardian, seoyeon.studentId(), "ABSENT", "2027-04-06") // 화요일이지만 35일 뒤
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("E027"));
        send(guardian, seoyeon.studentId(), "ABSENT", "2027-03-03") // 수요일: 수업 없음
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E018"));
        send(guardian, seoyeon.studentId(), "LATE", NEXT_TUESDAY).andExpect(status().isCreated());
    }

    @Test
    void guardiansCancelPendingNoticesAndRejectionsReachTheFeed() throws Exception {
        Long cancelled = sendOk(guardian, seoyeon.studentId(), "ABSENT", NEXT_TUESDAY);
        // 같은 자녀에 연결된 다른 보호자도 취소할 수 있다
        Long other = linkedGuardian(storeId, owner, seoyeon.studentId());
        postAs(other, childUrl(seoyeon.studentId()) + "/attendance-notices/" + cancelled + "/cancel")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        postAs(owner, noticeUrl(cancelled) + "/confirm")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E029"));
        // 취소한 뒤에는 다시 보낼 수 있다
        Long rejected = sendOk(guardian, seoyeon.studentId(), "ABSENT", NEXT_TUESDAY);
        now(TODAY + "T11:00:00");
        postAs(owner, noticeUrl(rejected) + "/reject")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));

        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items[0].type").value("ATTENDANCE_NOTICE"))
                .andExpect(jsonPath("$.items[0].notice.status").value("REJECTED"));
        assertMarks(seoyeon.studentId(), 0);
    }

    @Test
    void teachersSeeOnlyNoticesOfTheirStudentsAndCannotDecide() throws Exception {
        Long jihoGuardian = linkedGuardian(storeId, owner, jiho.studentId());
        Long minjunGuardian = linkedGuardian(storeId, owner, minjun.studentId());
        Long seoyeonNotice = sendOk(guardian, seoyeon.studentId(), "ABSENT", TODAY);
        sendOk(minjunGuardian, minjun.studentId(), "LATE", TODAY);
        sendOk(jihoGuardian, jiho.studentId(), "ABSENT", TODAY);

        getAs(owner, base(storeId) + "/attendance-notices?date=" + TODAY)
                .andExpect(jsonPath("$[*].studentName", containsInAnyOrder("이서연", "김민준", "박지호")));
        // 강사는 담당 수업(수학) 학생만 — 영어만 듣는 지호는 빠진다
        getAs(teacher, base(storeId) + "/attendance-notices?date=" + TODAY)
                .andExpect(jsonPath("$[*].studentName", containsInAnyOrder("이서연", "김민준")));
        getAs(teacher, base(storeId) + "/students/" + jiho.studentId() + "/attendance-notices")
                .andExpect(jsonPath("$", hasSize(0)));
        postAs(teacher, noticeUrl(seoyeonNotice) + "/confirm").andExpect(status().isForbidden());
    }

    @Test
    void othersCannotSendOrSeeNotices() throws Exception {
        Long stranger = createUser();
        send(stranger, seoyeon.studentId(), "ABSENT", TODAY)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("G003"));
        getAs(stranger, childUrl(seoyeon.studentId()) + "/attendance-notices").andExpect(status().isNotFound());
        Long noticeId = sendOk(guardian, seoyeon.studentId(), "ABSENT", TODAY);

        // 다른 학원 원장은 이 학원 연락을 처리할 수 없다
        Long otherOwner = createUser();
        Long otherStore = createAcademy(otherOwner);
        postAs(otherOwner, base(otherStore) + "/attendance-notices/" + noticeId + "/confirm")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E026"));
        postAs(otherOwner, noticeUrl(noticeId) + "/confirm").andExpect(status().isForbidden());
        // 다른 자녀 경로로 취소하려 해도 없음
        Long jihoGuardian = linkedGuardian(storeId, owner, jiho.studentId());
        postAs(jihoGuardian, childUrl(jiho.studentId()) + "/attendance-notices/" + noticeId + "/cancel")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E026"));
    }

    @Test
    void onlyActiveStudentsCanReceiveNotices() throws Exception {
        postAs(owner, studentsUrl(storeId) + "/" + seoyeon.studentId() + "/leave").andExpect(status().isOk());
        send(guardian, seoyeon.studentId(), "ABSENT", NEXT_TUESDAY)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E003"));
    }

    private void assertMarks(Long studentId, int expected) {
        org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_session_marks WHERE student_id = ?", Integer.class, studentId))
                .isEqualTo(expected);
    }
}
