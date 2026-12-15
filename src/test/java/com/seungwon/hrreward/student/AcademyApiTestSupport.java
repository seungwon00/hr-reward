package com.seungwon.hrreward.student;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학원 API 통합 테스트 공통: 학원 만들기, 학생 등록(서면 동의 포함), 반 만들기.
// 출퇴근 테스트와 같은 시계 설정을 써서 스프링 컨텍스트를 함께 쓴다. 오늘은 2027-03-02(화) 10시
public abstract class AcademyApiTestSupport extends AttendanceApiTestSupport {

    protected static final String TODAY = "2027-03-02";

    @BeforeEach
    void fixToday() {
        now(TODAY + "T10:00:00");
    }

    protected Long createAcademy(Long ownerId) throws Exception {
        String body = postAs(ownerId, "/api/v1/stores", "{\"name\":\"한빛학원\",\"type\":\"ACADEMY\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.storeId")).longValue();
    }

    protected static String studentJson(String name, String classIdsJson) {
        return """
                {"name":"%s","grade":"E3","classIds":%s,
                 "consent":{"received":true,"guardianName":"김보호","evidenceNote":"수강신청서 철"}}
                """.formatted(name, classIdsJson);
    }

    // 등록 응답 JSON (PIN 원문 포함)
    protected String registerStudent(Long storeId, Long managerId, String name) throws Exception {
        return postAs(managerId, studentsUrl(storeId), studentJson(name, "[]"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    protected Long registerStudentId(Long storeId, Long managerId, String name) throws Exception {
        return ((Number) JsonPath.read(registerStudent(storeId, managerId, name), "$.student.studentId")).longValue();
    }

    protected Long createClass(Long storeId, Long managerId, String name) throws Exception {
        String body = postAs(managerId, classesUrl(storeId), "{\"name\":\"" + name + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.classId")).longValue();
    }

    protected static String studentsUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/students";
    }

    protected static String classesUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/classes";
    }
}
