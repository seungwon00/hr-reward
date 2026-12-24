package com.seungwon.hrreward.student.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.student.AcademyApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 오늘 = 2027-03-02(화).
 * A반(강사 T): 3/2부터 월·수 → 3/15부터 화요일로 변경. B반(강사 없음): 3/2부터 수요일.
 * 휴강 3/3 A반, 3/24 B반. 학원 전체 휴원 3/10
 */
class AcademyYearSummaryTest extends AcademyApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long teacher;
    private Long teacherMemberId;
    private Long classA;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        teacher = createUser();
        teacherMemberId = addActiveEmployee(storeId, owner, teacher);
        String body = postAs(owner, classesUrl(storeId),
                "{\"name\":\"A반\",\"teacherMemberId\":" + teacherMemberId + "}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        classA = ((Number) JsonPath.read(body, "$.classId")).longValue();
        Long classB = createClass(storeId, owner, "B반");

        putAs(owner, slotsUrl(classA), """
                {"effectiveFrom":"2027-03-02","slots":[
                  {"dayOfWeek":1,"startTime":"15:00","endTime":"16:30"},
                  {"dayOfWeek":3,"startTime":"15:00","endTime":"16:30"}]}
                """).andExpect(status().isOk());
        putAs(owner, slotsUrl(classA), """
                {"effectiveFrom":"2027-03-15","slots":[{"dayOfWeek":2,"startTime":"17:00","endTime":"18:00"}]}
                """).andExpect(status().isOk());
        putAs(owner, slotsUrl(classB), """
                {"effectiveFrom":"2027-03-02","slots":[{"dayOfWeek":3,"startTime":"17:00","endTime":"18:00"}]}
                """).andExpect(status().isOk());

        postAs(owner, holidaysUrl(), "{\"date\":\"2027-03-03\",\"classId\":" + classA + ",\"reason\":\"강사 연수\"}")
                .andExpect(status().isCreated());
        postAs(owner, holidaysUrl(), "{\"date\":\"2027-03-24\",\"classId\":" + classB + "}")
                .andExpect(status().isCreated());
        postAs(owner, holidaysUrl(), "{\"date\":\"2027-03-10\",\"reason\":\"개원기념일\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void countsSessionsByDateWithTimetablePeriodsAndClosures() throws Exception {
        getAs(owner, summaryUrl() + "?year=2027")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2027))
                .andExpect(jsonPath("$.storeFirstYear").value(LocalDate.now().getYear()))
                // 3/3(수): A반 휴강 → B반만
                .andExpect(jsonPath("$.days[?(@.date == '2027-03-03')].sessionCount").value(1))
                // 3/8(월): A반 월요일
                .andExpect(jsonPath("$.days[?(@.date == '2027-03-08')].sessionCount").value(1))
                // 3/10(수): 학원 전체 휴원
                .andExpect(jsonPath("$.days[?(@.date == '2027-03-10')]", hasSize(0)))
                // 3/15(월): A반 월요일 시간표는 3/14에 끝났다
                .andExpect(jsonPath("$.days[?(@.date == '2027-03-15')]", hasSize(0)))
                // 3/16(화): A반 새 시간표
                .andExpect(jsonPath("$.days[?(@.date == '2027-03-16')].sessionCount").value(1))
                // 3/24(수): B반 휴강
                .andExpect(jsonPath("$.days[?(@.date == '2027-03-24')]", hasSize(0)))
                // 3/1(월): 시간표 시작 전
                .andExpect(jsonPath("$.days[?(@.date == '2027-03-01')]", hasSize(0)))
                .andExpect(jsonPath("$.closures", hasSize(3)))
                .andExpect(jsonPath("$.closures[0].date").value("2027-03-03"))
                .andExpect(jsonPath("$.closures[0].scope").value("CLASS"))
                .andExpect(jsonPath("$.closures[0].className").value("A반"))
                .andExpect(jsonPath("$.closures[0].reason").value("강사 연수"))
                .andExpect(jsonPath("$.closures[1].date").value("2027-03-10"))
                .andExpect(jsonPath("$.closures[1].scope").value("ACADEMY"))
                .andExpect(jsonPath("$.closures[1].className").doesNotExist())
                .andExpect(jsonPath("$.closures[1].reason").value("개원기념일"))
                .andExpect(jsonPath("$.closures[2].scope").value("CLASS"));
    }

    @Test
    void teacherFilterKeepsOnlyThatTeachersSessionsAndClosures() throws Exception {
        // A반: 3/8(월) 1회 + 3/16~12/28 화요일 42회
        getAs(owner, summaryUrl() + "?year=2027&teacherId=" + teacherMemberId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(43)))
                .andExpect(jsonPath("$.days[0].date").value("2027-03-08"))
                .andExpect(jsonPath("$.days[42].date").value("2027-12-28"))
                // B반 휴강(3/24)은 빠지고 A반 휴강·학원 전체 휴원만
                .andExpect(jsonPath("$.closures", hasSize(2)))
                .andExpect(jsonPath("$.closures[0].className").value("A반"))
                .andExpect(jsonPath("$.closures[1].scope").value("ACADEMY"));
    }

    @Test
    void teacherSeesOnlyOwnClasses() throws Exception {
        getAs(teacher, summaryUrl() + "?year=2027")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(43)));

        Long otherTeacher = createUser();
        Long otherTeacherMemberId = addActiveEmployee(storeId, owner, otherTeacher);
        getAs(teacher, summaryUrl() + "?year=2027&teacherId=" + otherTeacherMemberId)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
        // 담당 수업이 없는 강사: 회차 없음, 학원 전체 휴원만
        getAs(otherTeacher, summaryUrl() + "?year=2027")
                .andExpect(jsonPath("$.days", hasSize(0)))
                .andExpect(jsonPath("$.closures", hasSize(1)));
    }

    @Test
    void myEndpointReturnsOnlyOwnClassesEvenForOwner() throws Exception {
        getAs(teacher, summaryUrl() + "/me?year=2027").andExpect(jsonPath("$.days", hasSize(43)));
        // 원장님은 담당 수업이 없어 회차 없음
        getAs(owner, summaryUrl() + "/me?year=2027").andExpect(jsonPath("$.days", hasSize(0)));
    }

    @Test
    void managerSeesAllAndOtherAcademyIsHidden() throws Exception {
        Long manager = createUser();
        addActiveManager(storeId, owner, manager);
        getAs(manager, summaryUrl() + "?year=2027").andExpect(status().isOk())
                .andExpect(jsonPath("$.closures", hasSize(3)));

        Long otherOwner = createUser();
        Long otherAcademy = createAcademy(otherOwner);
        Long outsiderTeacher = addActiveEmployee(otherAcademy, otherOwner, createUser());
        getAs(otherOwner, summaryUrl() + "?year=2027").andExpect(status().isForbidden());
        getAs(owner, summaryUrl() + "?year=2027&teacherId=" + outsiderTeacher)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));

        // 일반 매장에는 학원 기능이 없다
        Long cafe = createStore(otherOwner);
        getAs(otherOwner, "/api/v1/stores/" + cafe + "/academy/year-summary?year=2027")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E008"));
    }

    private String summaryUrl() {
        return "/api/v1/stores/" + storeId + "/academy/year-summary";
    }

    private String holidaysUrl() {
        return "/api/v1/stores/" + storeId + "/academy-holidays";
    }

    private String slotsUrl(Long classId) {
        return classesUrl(storeId) + "/" + classId + "/schedules";
    }
}
