package com.seungwon.hrreward.kiosk;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.global.auth.AuthCsrfFilter;
import com.seungwon.hrreward.global.auth.KioskCookies;
import com.seungwon.hrreward.student.AcademyApiTestSupport;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 태블릿 통합 테스트 공통: 태블릿 추가 → 연결(쿠키) → PIN 조회·확정. 오늘은 2027-03-02(화) 10시
public abstract class KioskApiTestSupport extends AcademyApiTestSupport {

    protected static final String KIOSK = KioskCookies.PATH;

    protected record AddedDevice(Long deviceId, String code) {
    }

    protected record Pupil(Long studentId, String pin) {
    }

    protected AddedDevice addDevice(Long storeId, Long managerId) throws Exception {
        String body = postAs(managerId, devicesUrl(storeId), "{\"name\":\"입구 태블릿\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new AddedDevice(((Number) JsonPath.read(body, "$.device.deviceId")).longValue(),
                JsonPath.read(body, "$.pairingCode"));
    }

    protected ResultActions pair(String code) throws Exception {
        return mockMvc.perform(post(KIOSK + "/pair").header(AuthCsrfFilter.HEADER, "XMLHttpRequest")
                .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"" + code + "\"}"));
    }

    /** 태블릿을 추가하고 연결까지 마친 자격 토큰 (쿠키 값) */
    protected String pairedDevice(Long storeId, Long managerId) throws Exception {
        return pair(addDevice(storeId, managerId).code()).andExpect(status().isOk())
                .andReturn().getResponse().getCookie(KioskCookies.NAME).getValue();
    }

    protected ResultActions kioskGet(String token, String path) throws Exception {
        return mockMvc.perform(withCookie(get(KIOSK + path), token));
    }

    protected ResultActions kioskPost(String token, String path, String json) throws Exception {
        return mockMvc.perform(withCookie(post(KIOSK + path), token).header(AuthCsrfFilter.HEADER, "XMLHttpRequest")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected ResultActions lookup(String token, String pin) throws Exception {
        return kioskPost(token, "/lookup", "{\"pin\":\"" + pin + "\"}");
    }

    protected String lookupOk(String token, String pin) throws Exception {
        String body = lookup(token, pin).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.confirmId");
    }

    protected ResultActions confirm(String token, String confirmId) throws Exception {
        return kioskPost(token, "/confirm", "{\"confirmId\":\"" + confirmId + "\"}");
    }

    protected ResultActions cancel(String token, String confirmId) throws Exception {
        return kioskPost(token, "/cancel", "{\"confirmId\":\"" + confirmId + "\"}");
    }

    /** PIN 입력 → 맞아요까지 */
    protected ResultActions tap(String token, String pin) throws Exception {
        return confirm(token, lookupOk(token, pin));
    }

    protected Pupil registerPupil(Long storeId, Long managerId, String name, Long... classIds) throws Exception {
        StringBuilder ids = new StringBuilder("[");
        for (int i = 0; i < classIds.length; i++) {
            ids.append(i == 0 ? "" : ",").append(classIds[i]);
        }
        String body = postAs(managerId, studentsUrl(storeId), studentJson(name, ids.append("]").toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Pupil(((Number) JsonPath.read(body, "$.student.studentId")).longValue(), JsonPath.read(body, "$.pin"));
    }

    /** 오늘부터 화요일(2) start~end 수업이 있는 반 */
    protected Long createTuesdayClass(Long storeId, Long managerId, String name, Long teacherMemberId, String start,
                                      String end) throws Exception {
        String body = postAs(managerId, classesUrl(storeId), "{\"name\":\"" + name + "\",\"teacherMemberId\":"
                + teacherMemberId + "}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long classId = ((Number) JsonPath.read(body, "$.classId")).longValue();
        putAs(managerId, classesUrl(storeId) + "/" + classId + "/schedules", """
                {"effectiveFrom":"%s","slots":[{"dayOfWeek":2,"startTime":"%s","endTime":"%s"}]}
                """.formatted(TODAY, start, end)).andExpect(status().isOk());
        return classId;
    }

    protected Integer openVisits(Long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_visits WHERE student_id = ? AND open_student_id IS NOT NULL",
                Integer.class, studentId);
    }

    protected Integer visits(Long studentId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM student_visits WHERE student_id = ?",
                Integer.class, studentId);
    }

    protected static String devicesUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/kiosk-devices";
    }

    private static MockHttpServletRequestBuilder withCookie(MockHttpServletRequestBuilder builder, String token) {
        return token == null ? builder : builder.cookie(new Cookie(KioskCookies.NAME, token));
    }
}
