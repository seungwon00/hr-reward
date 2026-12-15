package com.seungwon.hrreward.studentattendance.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.kiosk.KioskApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 오늘 출석 보드·학생 달력·방문 수정·사유 결석/출석 인정. 오늘은 2027-03-02(화).
// 수학(담당 강사) 화 15:00~16:00, 영어(담당 없음) 화 17:00~18:00. 민준은 수학, 서연은 수학+영어
class StudentAttendanceControllerTest extends KioskApiTestSupport {

    private Long owner;
    private Long teacher;
    private Long storeId;
    private Long mathId;
    private Long englishId;
    private Pupil minjun;
    private Pupil seoyeon;
    private String tablet;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        teacher = createUser();
        storeId = createAcademy(owner);
        Long teacherMemberId = addActiveEmployee(storeId, owner, teacher);
        mathId = createTuesdayClass(storeId, owner, "수학", teacherMemberId, "15:00", "16:00");
        englishId = createTuesdayClass(storeId, owner, "영어", null, "17:00", "18:00");
        minjun = registerPupil(storeId, owner, "김민준", mathId);
        seoyeon = registerPupil(storeId, owner, "이서연", mathId, englishId);
        tablet = pairedDevice(storeId, owner);
    }

    @Test
    void boardShowsTodaysSessionsInOrder() throws Exception {
        getAs(owner, boardUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(TODAY))
                .andExpect(jsonPath("$.sessions", hasSize(2)))
                .andExpect(jsonPath("$.sessions[0].className").value("수학"))
                .andExpect(jsonPath("$.sessions[0].startTime").value("15:00:00"))
                .andExpect(jsonPath("$.sessions[0].students", hasSize(2)))
                .andExpect(jsonPath("$.sessions[0].students[0].name").value("김민준"))
                .andExpect(jsonPath("$.sessions[0].students[0].attendance.status").value("UPCOMING"))
                .andExpect(jsonPath("$.sessions[1].className").value("영어"))
                .andExpect(jsonPath("$.sessions[1].students", hasSize(1)));
    }

    @Test
    void boardFollowsTheTablet() throws Exception {
        now(TODAY + "T14:50:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());

        now(TODAY + "T15:10:00");
        getAs(owner, boardUrl())
                .andExpect(jsonPath("$.sessions[0].students[0].attendance.status").value("IN_CLASS"))
                .andExpect(jsonPath("$.sessions[0].students[0].attendance.checkInAt").value(TODAY + "T14:50:00"))
                .andExpect(jsonPath("$.sessions[0].students[1].attendance.status").value("NOT_ARRIVED"));

        now(TODAY + "T15:52:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        now(TODAY + "T18:30:00");
        getAs(owner, boardUrl())
                .andExpect(jsonPath("$.sessions[0].students[0].attendance.status").value("EARLY_LEAVE"))
                .andExpect(jsonPath("$.sessions[0].students[0].attendance.checkOutAt").value(TODAY + "T15:52:00"))
                .andExpect(jsonPath("$.sessions[0].students[1].attendance.status").value("ABSENT"));
    }

    @Test
    void boardShowsWhoIsInTheAcademyApartFromTheClassJudgement() throws Exception {
        // 수업(15:00)보다 60분 넘게 일찍 와서 아직 회차에 연결되지 않아도 "학원에 있음"
        now(TODAY + "T00:07:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        now(TODAY + "T13:30:00");
        tap(tablet, seoyeon.pin()).andExpect(status().isOk());
        now(TODAY + "T13:45:00");
        tap(tablet, seoyeon.pin()).andExpect(status().isOk());

        now(TODAY + "T13:50:00");
        for (Long viewer : new Long[]{owner, teacher}) {
            getAs(viewer, boardUrl())
                    .andExpect(jsonPath("$.sessions[0].students[0].presence.state").value("IN_ACADEMY"))
                    .andExpect(jsonPath("$.sessions[0].students[0].presence.checkInAt").value(TODAY + "T00:07:00"))
                    .andExpect(jsonPath("$.sessions[0].students[0].attendance.status").value("UPCOMING"))
                    .andExpect(jsonPath("$.sessions[0].students[1].presence.state").value("LEFT"))
                    .andExpect(jsonPath("$.sessions[0].students[1].presence.checkOutAt").value(TODAY + "T13:45:00"));
        }
    }

    @Test
    void studentWithoutVisitIsNotYet() throws Exception {
        getAs(owner, boardUrl())
                .andExpect(jsonPath("$.sessions[0].students[0].presence.state").value("NOT_YET"))
                .andExpect(jsonPath("$.sessions[0].students[0].presence.checkInAt").value(nullValue()));
    }

    @Test
    void teacherSeesOnlyTheirClasses() throws Exception {
        getAs(teacher, boardUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions", hasSize(1)))
                .andExpect(jsonPath("$.sessions[0].className").value("수학"));
    }

    @Test
    void holidayRemovesTheSession() throws Exception {
        postAs(owner, "/api/v1/stores/" + storeId + "/academy-holidays",
                "{\"date\":\"" + TODAY + "\",\"classId\":" + englishId + "}").andExpect(status().isCreated());

        getAs(owner, boardUrl()).andExpect(jsonPath("$.sessions", hasSize(1)));
    }

    @Test
    void monthCalendarJudgesEachSessionAndListsHolidays() throws Exception {
        postAs(owner, "/api/v1/stores/" + storeId + "/academy-holidays",
                "{\"date\":\"2027-03-09\",\"reason\":\"개교기념일\"}").andExpect(status().isCreated());
        now(TODAY + "T15:08:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        now(TODAY + "T15:50:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        now(TODAY + "T18:30:00");

        // 화요일 3/2·16·23·30 (3/9 휴원)
        getAs(owner, monthUrl(minjun.studentId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("김민준"))
                .andExpect(jsonPath("$.month").value("2027-03"))
                .andExpect(jsonPath("$.sessions", hasSize(4)))
                .andExpect(jsonPath("$.sessions[0].date").value(TODAY))
                .andExpect(jsonPath("$.sessions[0].attendance.status").value("LATE"))
                .andExpect(jsonPath("$.sessions[0].attendance.late").value(true))
                .andExpect(jsonPath("$.sessions[0].attendance.earlyLeave").value(true))
                .andExpect(jsonPath("$.sessions[1].date").value("2027-03-16"))
                .andExpect(jsonPath("$.sessions[1].attendance.status").value("UPCOMING"))
                .andExpect(jsonPath("$.visits", hasSize(1)))
                .andExpect(jsonPath("$.visits[0].source").value("KIOSK"))
                .andExpect(jsonPath("$.holidays", hasSize(1)))
                .andExpect(jsonPath("$.holidays[0].reason").value("개교기념일"));
    }

    @Test
    void teacherSeesOnlyStudentsOfTheirClassesWithoutRawVisits() throws Exception {
        Pupil englishOnly = registerPupil(storeId, owner, "박지호", englishId);

        getAs(teacher, monthUrl(seoyeon.studentId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessions[*].className").value(org.hamcrest.Matchers.everyItem(
                        org.hamcrest.Matchers.is("수학"))))
                .andExpect(jsonPath("$.visits").value(nullValue()));
        getAs(teacher, monthUrl(englishOnly.studentId()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
    }

    @Test
    void managerAddsCorrectsAndVoidsVisits() throws Exception {
        now(TODAY + "T18:30:00");
        String body = postAs(owner, visitsUrl(), """
                {"studentId":%d,"checkInAt":"%sT14:58:00","checkOutAt":"%sT15:59:00"}
                """.formatted(seoyeon.studentId(), TODAY, TODAY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andReturn().getResponse().getContentAsString();
        Long visitId = ((Number) JsonPath.read(body, "$.visitId")).longValue();
        getAs(owner, boardUrl())
                .andExpect(jsonPath("$.sessions[0].students[1].attendance.status").value("PRESENT"))
                .andExpect(jsonPath("$.sessions[1].students[0].attendance.status").value("ABSENT"));

        patchAs(owner, visitsUrl() + "/" + visitId, """
                {"checkInAt":"%sT15:20:00","checkOutAt":"%sT15:59:00"}
                """.formatted(TODAY, TODAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkInAt").value(TODAY + "T14:58:00"))
                .andExpect(jsonPath("$.effectiveCheckInAt").value(TODAY + "T15:20:00"))
                .andExpect(jsonPath("$.corrected").value(true));
        getAs(owner, boardUrl()).andExpect(jsonPath("$.sessions[0].students[1].attendance.status").value("LATE"));

        postAs(owner, visitsUrl() + "/" + visitId + "/void").andExpect(status().isOk())
                .andExpect(jsonPath("$.voided").value(true));
        getAs(owner, boardUrl()).andExpect(jsonPath("$.sessions[0].students[1].attendance.status").value("ABSENT"));
        postAs(owner, visitsUrl() + "/" + visitId + "/void")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E020"));
    }

    @Test
    void manualVisitRejectsFutureAndReversedTimes() throws Exception {
        postAs(owner, visitsUrl(), """
                {"studentId":%d,"checkInAt":"%sT15:00:00","checkOutAt":"%sT16:00:00"}
                """.formatted(minjun.studentId(), TODAY, TODAY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
        postAs(owner, visitsUrl(), """
                {"studentId":%d,"checkInAt":"%sT09:00:00","checkOutAt":"%sT08:00:00"}
                """.formatted(minjun.studentId(), TODAY, TODAY))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
    }

    @Test
    void openVisitCannotBeCorrectedButCanBeVoided() throws Exception {
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        Long visitId = jdbcTemplate.queryForObject("SELECT id FROM student_visits WHERE student_id = ?", Long.class,
                minjun.studentId());

        patchAs(owner, visitsUrl() + "/" + visitId, "{\"checkInAt\":\"" + TODAY + "T09:30:00\",\"checkOutAt\":\""
                + TODAY + "T09:50:00\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("E017"));
        postAs(owner, visitsUrl() + "/" + visitId + "/void").andExpect(status().isOk());

        // 무효 처리로 열린 방문이 닫혀 다시 등원할 수 있다
        now(TODAY + "T10:05:00");
        lookup(tablet, minjun.pin()).andExpect(jsonPath("$.action").value("CHECK_IN"));
    }

    @Test
    void excusedAndPresentOverrideMarks() throws Exception {
        Long englishSchedule = scheduleIdOf(englishId);
        now(TODAY + "T18:30:00");

        String body = putAs(owner, marksUrl(), markJson(seoyeon.studentId(), englishSchedule, TODAY, "EXCUSED", "병결"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("EXCUSED"))
                .andReturn().getResponse().getContentAsString();
        getAs(owner, boardUrl())
                .andExpect(jsonPath("$.sessions[1].students[0].attendance.status").value("EXCUSED"))
                .andExpect(jsonPath("$.sessions[1].students[0].attendance.markMemo").value("병결"));

        // 같은 회차는 덮어쓴다
        putAs(owner, marksUrl(), markJson(seoyeon.studentId(), englishSchedule, TODAY, "PRESENT_OVERRIDE", null))
                .andExpect(status().isOk());
        getAs(owner, boardUrl())
                .andExpect(jsonPath("$.sessions[1].students[0].attendance.status").value("PRESENT_OVERRIDE"));

        Long markId = ((Number) JsonPath.read(body, "$.markId")).longValue();
        deleteAs(owner, marksUrl() + "/" + markId).andExpect(status().isNoContent());
        getAs(owner, boardUrl()).andExpect(jsonPath("$.sessions[1].students[0].attendance.status").value("ABSENT"));
        deleteAs(owner, marksUrl() + "/" + markId)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E019"));
    }

    @Test
    void marksNeedARealSessionOfThatStudent() throws Exception {
        Long englishSchedule = scheduleIdOf(englishId);

        // 민준은 영어를 듣지 않는다 / 수요일에는 수업이 없다
        putAs(owner, marksUrl(), markJson(minjun.studentId(), englishSchedule, TODAY, "EXCUSED", null))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E018"));
        putAs(owner, marksUrl(), markJson(seoyeon.studentId(), englishSchedule, "2027-03-03", "EXCUSED", null))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E018"));
        // 출석 인정은 지난 수업에만 (사유 결석은 미리 해도 된다)
        putAs(owner, marksUrl(), markJson(seoyeon.studentId(), englishSchedule, "2027-03-09", "PRESENT_OVERRIDE", null))
                .andExpect(status().isBadRequest());
        putAs(owner, marksUrl(), markJson(seoyeon.studentId(), englishSchedule, "2027-03-09", "EXCUSED", null))
                .andExpect(status().isOk());
    }

    @Test
    void teachersCannotChangeAttendance() throws Exception {
        now(TODAY + "T18:30:00");
        postAs(teacher, visitsUrl(), """
                {"studentId":%d,"checkInAt":"%sT14:58:00","checkOutAt":"%sT15:59:00"}
                """.formatted(minjun.studentId(), TODAY, TODAY)).andExpect(status().isForbidden());
        putAs(teacher, marksUrl(), markJson(minjun.studentId(), scheduleIdOf(mathId), TODAY, "EXCUSED", null))
                .andExpect(status().isForbidden());
    }

    @Test
    void storesHaveNoStudentAttendance() throws Exception {
        Long storeOwner = createUser();
        Long store = createStore(storeOwner);

        getAs(storeOwner, "/api/v1/stores/" + store + "/student-attendance/today")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E008"));
    }

    @Test
    void otherAcademysStudentIsNotFound() throws Exception {
        Long other = createUser();
        Long otherStore = createAcademy(other);

        getAs(other, "/api/v1/stores/" + otherStore + "/students/" + minjun.studentId() + "/attendance?month=2027-03")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("E001"));
    }

    private Long scheduleIdOf(Long classId) throws Exception {
        String body = getAs(owner, classesUrl(storeId) + "/" + classId).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.schedules[0].scheduleId")).longValue();
    }

    private static String markJson(Long studentId, Long scheduleId, String date, String type, String memo) {
        return "{\"studentId\":" + studentId + ",\"scheduleId\":" + scheduleId + ",\"date\":\"" + date
                + "\",\"type\":\"" + type + "\",\"memo\":" + (memo == null ? "null" : "\"" + memo + "\"") + "}";
    }

    private String boardUrl() {
        return "/api/v1/stores/" + storeId + "/student-attendance/today";
    }

    private String monthUrl(Long studentId) {
        return "/api/v1/stores/" + storeId + "/students/" + studentId + "/attendance?month=2027-03";
    }

    private String visitsUrl() {
        return "/api/v1/stores/" + storeId + "/student-visits";
    }

    private String marksUrl() {
        return "/api/v1/stores/" + storeId + "/student-session-marks";
    }
}
