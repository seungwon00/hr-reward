package com.seungwon.hrreward.studentpoint;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.kiosk.KioskApiTestSupport;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 포인트 통합 테스트 공통: 매일 수업이 있는 반, 보상 규칙, 교환 상품
public abstract class StudentPointApiTestSupport extends KioskApiTestSupport {

    /** 오늘부터 월~일 매일 15:00~16:00 수업 */
    protected Long createDailyClass(Long storeId, Long managerId, String name) throws Exception {
        return createClassOn(storeId, managerId, name, 1, 2, 3, 4, 5, 6, 7);
    }

    /** 오늘부터 그 요일들(1 = 월) 15:00~16:00 수업 */
    protected Long createClassOn(Long storeId, Long managerId, String name, int... days) throws Exception {
        return createClassAt(storeId, managerId, name, "15:00", "16:00", days);
    }

    /** 오늘부터 그 요일들(1 = 월) start~end 수업 */
    protected Long createClassAt(Long storeId, Long managerId, String name, String start, String end, int... days)
            throws Exception {
        Long classId = createClass(storeId, managerId, name);
        StringBuilder slots = new StringBuilder();
        for (int day : days) {
            slots.append(slots.isEmpty() ? "" : ",")
                    .append("{\"dayOfWeek\":").append(day).append(",\"startTime\":\"").append(start)
                    .append("\",\"endTime\":\"").append(end).append("\"}");
        }
        putAs(managerId, classesUrl(storeId) + "/" + classId + "/schedules",
                "{\"effectiveFrom\":\"" + clock.instant().atZone(clock.getZone()).toLocalDate()
                        + "\",\"slots\":[" + slots + "]}")
                .andExpect(status().isOk());
        return classId;
    }

    protected Long createRule(Long storeId, Long managerId, String json) throws Exception {
        String body = postAs(managerId, base(storeId) + "/student-reward-rules", json)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.ruleId")).longValue();
    }

    /** 출석 N번마다 points점 (달마다 처음부터) */
    protected Long attendanceRule(Long storeId, Long managerId, String name, int threshold, int points)
            throws Exception {
        return createRule(storeId, managerId, """
                {"name":"%s","metric":"ATTENDANCE_DAYS","threshold":%d,"period":"MONTH","points":%d}
                """.formatted(name, threshold, points));
    }

    protected Long exchangeItem(Long storeId, Long managerId, String name, int price) throws Exception {
        String template = postAs(managerId, base(storeId) + "/coupon-templates",
                "{\"name\":\"" + name + "\",\"validDays\":30}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long templateId = ((Number) JsonPath.read(template, "$.templateId")).longValue();
        String body = postAs(managerId, base(storeId) + "/point-exchange-items",
                "{\"templateId\":" + templateId + ",\"price\":" + price + "}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.itemId")).longValue();
    }

    protected Integer balance(Long studentId) {
        return jdbcTemplate.queryForObject("SELECT point_balance FROM students WHERE id = ?", Integer.class, studentId);
    }

    protected Integer ledgerSum(Long studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM student_point_ledger WHERE student_id = ?", Integer.class, studentId);
    }

    protected Integer ledgerRows(Long studentId, String type) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_point_ledger WHERE student_id = ? AND type = ?", Integer.class,
                studentId, type);
    }

    protected static String base(Long storeId) {
        return "/api/v1/stores/" + storeId;
    }
}
