package com.seungwon.hrreward.coupon.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 쿠폰 종류 아이콘 (ui-refresh.md 6장): 허용 목록 검증, 생략 시 기본(null), 수정으로 바꾸기·지우기,
// 지급된 쿠폰은 스냅샷 없이 종류의 현재 아이콘을 따른다
class CouponIconTest extends AttendanceApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long employeeMemberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        employeeMemberId = addActiveEmployee(storeId, owner, employee);
        now("2030-12-03T15:00:00");
    }

    @Test
    void createStoresAnAllowedKeyAndOmittingItMeansNoIcon() throws Exception {
        postAs(owner, templatesUrl(), "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"COFFEE\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconKey").value("COFFEE"));
        postAs(owner, templatesUrl(), "{\"name\":\"음료\",\"validDays\":7}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.iconKey").value(nullValue()));

        assertThat(jdbcTemplate.queryForList(
                        "SELECT icon_key FROM coupon_templates WHERE store_id = ? ORDER BY id", String.class, storeId))
                .containsExactly("COFFEE", null);
    }

    @Test
    void unknownKeysAreRejectedWith400() throws Exception {
        postAs(owner, templatesUrl(), "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"ROCKET\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        // 소문자도 목록 밖이다
        postAs(owner, templatesUrl(), "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"coffee\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));

        Long templateId = createTemplate("{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"COFFEE\"}");
        putAs(owner, templatesUrl() + "/" + templateId, "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"ROCKET\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        getAs(owner, templatesUrl()).andExpect(jsonPath("$[0].iconKey").value("COFFEE"));
    }

    @Test
    void updateChangesKeepsOrClearsTheIcon() throws Exception {
        Long templateId = createTemplate("{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"COFFEE\"}");
        String url = templatesUrl() + "/" + templateId;

        putAs(owner, url, "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"DRINK\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.iconKey").value("DRINK"));
        // 아이콘을 모르는 기존 화면처럼 생략하면 그대로
        putAs(owner, url, "{\"name\":\"아메리카노\",\"validDays\":7}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("아메리카노"))
                .andExpect(jsonPath("$.iconKey").value("DRINK"));
        // 빈 문자열이면 지운다
        putAs(owner, url, "{\"name\":\"아메리카노\",\"validDays\":7,\"iconKey\":\"\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.iconKey").value(nullValue()));
    }

    @Test
    void issuedCouponsFollowTheTemplatesCurrentIcon() throws Exception {
        Long templateId = createTemplate("{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"COFFEE\"}");
        postAs(owner, couponsUrl(), "{\"templateId\":" + templateId + ",\"memberIds\":[" + employeeMemberId + "]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].iconKey").value("COFFEE"));

        putAs(owner, templatesUrl() + "/" + templateId, "{\"name\":\"식사\",\"validDays\":7,\"iconKey\":\"MEAL\"}")
                .andExpect(status().isOk());

        // 이름은 지급 때 스냅샷 그대로, 아이콘은 종류의 지금 아이콘
        getAs(employee, couponsUrl() + "/me")
                .andExpect(jsonPath("$[0].name").value("커피"))
                .andExpect(jsonPath("$[0].iconKey").value("MEAL"));
        getAs(owner, couponsUrl())
                .andExpect(jsonPath("$.items[0].iconKey").value("MEAL"));
    }

    @Test
    void unknownKeysInTheDatabaseReadAsNoIcon() throws Exception {
        Long templateId = createTemplate("{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"COFFEE\"}");
        postAs(owner, couponsUrl(), "{\"templateId\":" + templateId + ",\"memberIds\":[" + employeeMemberId + "]}")
                .andExpect(status().isCreated());
        // 목록에서 지운 키나 직접 넣은 값: 조회가 깨지지 않고 기본 아이콘(null)
        jdbcTemplate.update("UPDATE coupon_templates SET icon_key = 'UNKNOWN_KEY' WHERE id = ?", templateId);

        getAs(owner, templatesUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].templateId").value(templateId))
                .andExpect(jsonPath("$[0].iconKey").value(nullValue()));
        getAs(owner, couponsUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].iconKey").value(nullValue()));
        getAs(employee, couponsUrl() + "/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].iconKey").value(nullValue()));
    }

    @Test
    void otherStoresCannotChangeTheIcon() throws Exception {
        Long templateId = createTemplate("{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"COFFEE\"}");
        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);

        putAs(otherOwner, "/api/v1/stores/" + otherStore + "/coupon-templates/" + templateId,
                "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"HEART\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("P001"));
        putAs(otherOwner, templatesUrl() + "/" + templateId, "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"HEART\"}")
                .andExpect(status().isForbidden());
        putAs(employee, templatesUrl() + "/" + templateId, "{\"name\":\"커피\",\"validDays\":7,\"iconKey\":\"HEART\"}")
                .andExpect(status().isForbidden());

        getAs(owner, templatesUrl()).andExpect(jsonPath("$[0].iconKey").value("COFFEE"));
    }

    private Long createTemplate(String json) throws Exception {
        String body = postAs(owner, templatesUrl(), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.templateId")).longValue();
    }

    private String couponsUrl() {
        return "/api/v1/stores/" + storeId + "/coupons";
    }

    private String templatesUrl() {
        return "/api/v1/stores/" + storeId + "/coupon-templates";
    }
}
