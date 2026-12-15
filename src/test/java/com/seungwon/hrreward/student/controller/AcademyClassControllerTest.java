package com.seungwon.hrreward.student.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.student.AcademyApiTestSupport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AcademyClassControllerTest extends AcademyApiTestSupport {

    private static final String MON_WED = """
            {"effectiveFrom":"%s","slots":[
              {"dayOfWeek":1,"startTime":"15:00","endTime":"16:30"},
              {"dayOfWeek":3,"startTime":"15:00","endTime":"16:30"}]}
            """;

    @Test
    void activeClassNamesMustBeUnique() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "A반");

        postAs(owner, classesUrl(storeId), "{\"name\":\"A반\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E012"));
        // 운영을 멈춘 반의 이름은 다시 쓸 수 있다
        postAs(owner, classesUrl(storeId) + "/" + classId + "/deactivate").andExpect(status().isOk());
        postAs(owner, classesUrl(storeId), "{\"name\":\"A반\"}").andExpect(status().isCreated());
        postAs(owner, classesUrl(storeId) + "/" + classId + "/activate")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E012"));
    }

    @Test
    void overlappingSlotsOnTheSameDayAreRejected() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "A반");

        putAs(owner, schedulesUrl(storeId, classId), """
                {"effectiveFrom":"2027-03-02","slots":[
                  {"dayOfWeek":1,"startTime":"15:00","endTime":"16:30"},
                  {"dayOfWeek":1,"startTime":"16:00","endTime":"17:00"}]}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E006"));
        putAs(owner, schedulesUrl(storeId, classId), """
                {"effectiveFrom":"2027-03-02","slots":[{"dayOfWeek":1,"startTime":"16:00","endTime":"15:00"}]}
                """)
                .andExpect(status().isBadRequest());
    }

    @Test
    void scheduleChangesKeepPastRowsAndReplaceFromTheEffectiveDate() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "A반");

        putAs(owner, schedulesUrl(storeId, classId), MON_WED.formatted(TODAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedules", hasSize(2)));
        // 다음 주 월요일(3/8)부터 화요일로 바꾸기로 예정 → 월·수 행은 3/7까지
        putAs(owner, schedulesUrl(storeId, classId), """
                {"effectiveFrom":"2027-03-08","slots":[{"dayOfWeek":2,"startTime":"17:00","endTime":"18:00"}]}
                """).andExpect(status().isOk());
        // 마음을 바꿔 3/5부터 목요일로: 아직 시작 안 한 3/8 화요일 행은 지우고, 월·수 행은 3/4까지
        putAs(owner, schedulesUrl(storeId, classId), """
                {"effectiveFrom":"2027-03-05","slots":[{"dayOfWeek":4,"startTime":"17:00","endTime":"18:00"}]}
                """).andExpect(status().isOk());

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT day_of_week, CAST(valid_from AS CHAR) AS valid_from, CAST(valid_to AS CHAR) AS valid_to
                FROM class_schedules WHERE class_id = ? ORDER BY valid_from, day_of_week
                """, classId);
        assertThat(rows).extracting(r -> r.get("day_of_week") + " " + r.get("valid_from") + "~" + r.get("valid_to"))
                .containsExactly("1 2027-03-02~2027-03-04", "3 2027-03-02~2027-03-04", "4 2027-03-05~null");

        // 지난 날짜부터는 바꿀 수 없다
        putAs(owner, schedulesUrl(storeId, classId), MON_WED.formatted("2027-03-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    @Test
    void enrollmentRequiresAnActiveStudentAndIsUniquePerClass() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "A반");
        Long studentId = registerStudentId(storeId, owner, "김민수");
        String enroll = "{\"studentId\":" + studentId + "}";

        postAs(owner, enrollmentsUrl(storeId, classId), enroll)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students[0].name").value("김민수"));
        postAs(owner, enrollmentsUrl(storeId, classId), enroll)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E007"));

        deleteAs(owner, enrollmentsUrl(storeId, classId) + "/" + studentId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students", hasSize(0)));
        deleteAs(owner, enrollmentsUrl(storeId, classId) + "/" + studentId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E013"));

        postAs(owner, studentsUrl(storeId) + "/" + studentId + "/leave").andExpect(status().isOk());
        postAs(owner, enrollmentsUrl(storeId, classId), enroll)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E003"));
    }

    @Test
    void teachersSeeOnlyTheirOwnClassesWithStudents() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long teacher = createUser();
        Long teacherMemberId = addActiveEmployee(storeId, owner, teacher);
        String body = postAs(owner, classesUrl(storeId), "{\"name\":\"내 반\",\"teacherMemberId\":" + teacherMemberId + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.teacherMemberId").value(teacherMemberId))
                .andReturn().getResponse().getContentAsString();
        Long mine = ((Number) JsonPath.read(body, "$.classId")).longValue();
        createClass(storeId, owner, "남의 반");
        Long studentId = registerStudentId(storeId, owner, "김민수");
        postAs(owner, enrollmentsUrl(storeId, mine), "{\"studentId\":" + studentId + "}").andExpect(status().isOk());
        putAs(owner, schedulesUrl(storeId, mine), MON_WED.formatted(TODAY)).andExpect(status().isOk());

        getAs(teacher, classesUrl(storeId) + "/mine")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("내 반"))
                .andExpect(jsonPath("$[0].students[0].name").value("김민수"))
                .andExpect(jsonPath("$[0].schedules", hasSize(2)));
    }

    @Test
    void teacherMustBeAnActiveMemberOfThisAcademy() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long otherOwner = createUser();
        Long otherStore = createAcademy(otherOwner);
        Long outsider = addActiveEmployee(otherStore, otherOwner, createUser());

        postAs(owner, classesUrl(storeId), "{\"name\":\"A반\",\"teacherMemberId\":" + outsider + "}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));
    }

    @Test
    void holidaysAreUniquePerDayAndTarget() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long classId = createClass(storeId, owner, "A반");
        String url = "/api/v1/stores/" + storeId + "/academy-holidays";

        postAs(owner, url, "{\"date\":\"2027-03-03\",\"reason\":\"개학\"}").andExpect(status().isCreated());
        postAs(owner, url, "{\"date\":\"2027-03-03\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("E014"));
        String body = postAs(owner, url, "{\"date\":\"2027-03-03\",\"classId\":" + classId + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.className").value("A반"))
                .andReturn().getResponse().getContentAsString();

        getAs(owner, url + "?from=2027-03-01&to=2027-03-31").andExpect(jsonPath("$", hasSize(2)));
        deleteAs(owner, url + "/" + JsonPath.read(body, "$.holidayId")).andExpect(status().isNoContent());
        getAs(owner, url + "?from=2027-03-01&to=2027-03-31").andExpect(jsonPath("$", hasSize(1)));
    }

    private static String schedulesUrl(Long storeId, Long classId) {
        return classesUrl(storeId) + "/" + classId + "/schedules";
    }

    private static String enrollmentsUrl(Long storeId, Long classId) {
        return classesUrl(storeId) + "/" + classId + "/enrollments";
    }
}
