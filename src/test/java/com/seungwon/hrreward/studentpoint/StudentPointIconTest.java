package com.seungwon.hrreward.studentpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보상 규칙 아이콘과 교환 상품·교환 쿠폰 아이콘 (ui-refresh.md 6장, D4 (a)).
// 매일 15:00~16:00 수업. 오늘은 2027-03-02(화)
class StudentPointIconTest extends StudentPointApiTestSupport {

    private Long owner;
    private Long storeId;
    private Pupil minjun;
    private String tablet;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        Long classId = createDailyClass(storeId, owner, "수학");
        minjun = registerPupil(storeId, owner, "김민준", classId);
        tablet = pairedDevice(storeId, owner);
    }

    @Test
    void ruleIconIsOptionalAndValidated() throws Exception {
        postAs(owner, rulesUrl(), ruleJson("간식", "\"SNACK\""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconKey").value("SNACK"));
        postAs(owner, rulesUrl(), ruleJson("칭찬", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconKey").value(nullValue()));
        postAs(owner, rulesUrl(), ruleJson("로켓", "\"ROCKET\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));

        getAs(owner, rulesUrl())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].iconKey").value("SNACK"))
                .andExpect(jsonPath("$[1].iconKey").value(nullValue()));
    }

    @Test
    void ruleUpdateChangesKeepsOrClearsTheIcon() throws Exception {
        Long ruleId = createRule(storeId, owner, ruleJson("간식", "\"SNACK\""));
        String url = rulesUrl() + "/" + ruleId;

        patchAs(owner, url, "{\"name\":\"간식\",\"points\":100,\"iconKey\":\"ICE_CREAM\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.iconKey").value("ICE_CREAM"));
        // 생략하면 그대로
        patchAs(owner, url, "{\"name\":\"아이스크림\",\"points\":200}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points").value(200))
                .andExpect(jsonPath("$.iconKey").value("ICE_CREAM"));
        patchAs(owner, url, "{\"name\":\"아이스크림\",\"points\":200,\"iconKey\":\"ROCKET\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        // 빈 문자열이면 지운다
        patchAs(owner, url, "{\"name\":\"아이스크림\",\"points\":200,\"iconKey\":\"\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.iconKey").value(nullValue()));
    }

    @Test
    void tabletNextRewardCarriesTheRuleIcon() throws Exception {
        createRule(storeId, owner, ruleJson("간식", "\"SNACK\""));

        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.nextReward.ruleName").value("간식"))
                .andExpect(jsonPath("$.points.nextReward.iconKey").value("SNACK"))
                .andExpect(jsonPath("$.points.nextReward.remaining").value(2));
    }

    @Test
    void tabletNextRewardIconIsNullWithoutOne() throws Exception {
        attendanceRule(storeId, owner, "간식", 3, 100);

        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.nextReward.ruleName").value("간식"))
                .andExpect(jsonPath("$.points.nextReward.iconKey").value(nullValue()));
    }

    @Test
    void unknownRuleKeysInTheDatabaseReadAsNoIcon() throws Exception {
        Long ruleId = createRule(storeId, owner, ruleJson("간식", "\"SNACK\""));
        jdbcTemplate.update("UPDATE student_reward_rules SET icon_key = 'UNKNOWN_KEY' WHERE id = ?", ruleId);

        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.nextReward.ruleName").value("간식"))
                .andExpect(jsonPath("$.points.nextReward.iconKey").value(nullValue()));
        getAs(owner, rulesUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].iconKey").value(nullValue()));
    }

    @Test
    void exchangeItemsAndExchangedCouponsUseTheTemplatesIcon() throws Exception {
        Long templateId = ((Number) JsonPath.read(postAs(owner, base(storeId) + "/coupon-templates",
                "{\"name\":\"과자 1봉\",\"validDays\":30,\"iconKey\":\"SNACK\"}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.templateId")).longValue();
        Long itemId = ((Number) JsonPath.read(postAs(owner, base(storeId) + "/point-exchange-items",
                "{\"templateId\":" + templateId + ",\"price\":50}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconKey").value("SNACK"))
                .andReturn().getResponse().getContentAsString(), "$.itemId")).longValue();
        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":50,\"memo\":\"칭찬\"}").andExpect(status().isOk());
        postAs(owner, studentsUrl(storeId) + "/" + minjun.studentId() + "/exchanges", "{\"itemId\":" + itemId + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconKey").value("SNACK"));

        // 쿠폰 종류 아이콘을 바꾸면 교환 상품과 이미 바꾼 쿠폰도 따라간다
        putAs(owner, base(storeId) + "/coupon-templates/" + templateId,
                "{\"name\":\"과자 1봉\",\"validDays\":30,\"iconKey\":\"CANDY\"}").andExpect(status().isOk());
        getAs(owner, base(storeId) + "/point-exchange-items").andExpect(jsonPath("$[0].iconKey").value("CANDY"));
        getAs(owner, pointsUrl()).andExpect(jsonPath("$.coupons[0].iconKey").value("CANDY"));
        getAs(owner, base(storeId) + "/coupons").andExpect(jsonPath("$.items[0].iconKey").value("CANDY"));
    }

    @Test
    void otherAcademiesCannotChangeARulesIcon() throws Exception {
        Long ruleId = createRule(storeId, owner, ruleJson("간식", "\"SNACK\""));
        Long otherOwner = createUser();
        Long otherStore = createAcademy(otherOwner);
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);

        patchAs(otherOwner, base(otherStore) + "/student-reward-rules/" + ruleId,
                "{\"name\":\"간식\",\"points\":100,\"iconKey\":\"HEART\"}")
                .andExpect(status().isNotFound());
        patchAs(otherOwner, rulesUrl() + "/" + ruleId, "{\"name\":\"간식\",\"points\":100,\"iconKey\":\"HEART\"}")
                .andExpect(status().isForbidden());
        patchAs(teacher, rulesUrl() + "/" + ruleId, "{\"name\":\"간식\",\"points\":100,\"iconKey\":\"HEART\"}")
                .andExpect(status().isForbidden());

        getAs(owner, rulesUrl()).andExpect(jsonPath("$[0].iconKey").value("SNACK"));
    }

    /** 출석 3번마다 100점. iconKey는 JSON 값 그대로(null이면 보내지 않음) */
    private static String ruleJson(String name, String iconKey) {
        String icon = iconKey == null ? "" : ",\"iconKey\":" + iconKey;
        return """
                {"name":"%s","metric":"ATTENDANCE_DAYS","threshold":3,"period":"MONTH","points":100%s}
                """.formatted(name, icon);
    }

    private String rulesUrl() {
        return base(storeId) + "/student-reward-rules";
    }

    private String pointsUrl() {
        return studentsUrl(storeId) + "/" + minjun.studentId() + "/points";
    }
}
