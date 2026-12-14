package com.seungwon.hrreward.payroll.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 급여 설정 API: 매장 급여 설정, 시급 이력(매장 기본 + 직원 덮어쓰기), 직원 급여 설정 (모두 OWNER)
class PaySettingsControllerTest extends StoreApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long memberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        memberId = addActiveEmployee(storeId, owner, createUser());
    }

    @Test
    void storeSettingsDefaultThenChange() throws Exception {
        getAs(owner, settingsUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workforceSize").value(nullValue()))
                .andExpect(jsonPath("$.payrollVisibleToEmployees").value(true))
                .andExpect(jsonPath("$.payDay").value(10))
                .andExpect(jsonPath("$.payMonthOffset").value(1));

        putAs(owner, settingsUrl(), "{\"workforceSize\":\"FIVE_OR_MORE\",\"payrollVisibleToEmployees\":false,"
                + "\"payDay\":25,\"payMonthOffset\":0}")
                .andExpect(status().isOk());
        getAs(owner, settingsUrl())
                .andExpect(jsonPath("$.workforceSize").value("FIVE_OR_MORE"))
                .andExpect(jsonPath("$.payrollVisibleToEmployees").value(false))
                .andExpect(jsonPath("$.payDay").value(25))
                .andExpect(jsonPath("$.payMonthOffset").value(0));

        // 지급일은 1~31일, 지급 달은 0(그 달)·1(다음 달)만
        putAs(owner, settingsUrl(), "{\"workforceSize\":\"FIVE_OR_MORE\",\"payrollVisibleToEmployees\":true,"
                + "\"payDay\":32,\"payMonthOffset\":1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        putAs(owner, settingsUrl(), "{\"workforceSize\":\"FIVE_OR_MORE\",\"payrollVisibleToEmployees\":true,"
                + "\"payDay\":10,\"payMonthOffset\":2}")
                .andExpect(status().isBadRequest());

        // 한 번 고른 뒤에는 미선택으로 되돌릴 수 없다
        putAs(owner, settingsUrl(), "{\"payrollVisibleToEmployees\":true}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    @Test
    void storeDefaultWageHistory() throws Exception {
        createWage(null, "10320", "2026-01-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberId").value(nullValue()))
                .andExpect(jsonPath("$.hourlyWage").value(10320))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.minimumWage").value(10320))
                .andExpect(jsonPath("$.belowMinimumWage").value(false));
        // 최저임금보다 낮아도 저장은 되고 경고만
        createWage(null, "10000", "2026-06-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.belowMinimumWage").value(true));

        getAs(owner, wagesUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].effectiveFrom").value("2026-06-01"))
                .andExpect(jsonPath("$[1].effectiveFrom").value("2026-01-01"));

        createWage(null, "11000", "2026-01-01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Y002"));
        // 매장 기본은 금액이 있어야 한다
        createWage(null, null, "2026-07-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("Y007"));
    }

    @Test
    void memberOverrideThenClearThenDelete() throws Exception {
        Long storeDefaultId = wageId(createWage(null, "10320", "2026-01-01"));
        Long overrideId = wageId(createWage(memberId, "12000", "2026-03-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberId").value(memberId)));

        getAs(owner, wagesUrl() + "?memberId=" + memberId)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].hourlyWage").value(12000));
        // 매장 기본 이력에는 직원 행이 섞이지 않는다
        getAs(owner, wagesUrl()).andExpect(jsonPath("$.length()").value(1));

        // 직원 행은 비우면 매장 기본을 따른다, 매장 기본은 못 비운다
        putAs(owner, wagesUrl() + "/" + overrideId, "{\"hourlyWage\":null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hourlyWage").value(nullValue()));
        putAs(owner, wagesUrl() + "/" + storeDefaultId, "{\"hourlyWage\":null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("Y007"));
        putAs(owner, wagesUrl() + "/" + storeDefaultId, "{\"hourlyWage\":0}")
                .andExpect(status().isBadRequest());

        deleteAs(owner, wagesUrl() + "/" + overrideId).andExpect(status().isNoContent());
        getAs(owner, wagesUrl() + "?memberId=" + memberId).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void otherStoreMemberOrWageIsNotFound() throws Exception {
        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);
        Long otherMember = addActiveEmployee(otherStore, otherOwner, createUser());
        Long otherWage = wageId(postAs(otherOwner, "/api/v1/stores/" + otherStore + "/hourly-wages",
                "{\"hourlyWage\":10320,\"effectiveFrom\":\"2026-01-01\"}"));

        createWage(otherMember, "12000", "2026-01-01")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));
        getAs(owner, wagesUrl() + "?memberId=" + otherMember).andExpect(status().isNotFound());
        getAs(owner, profileUrl(otherMember)).andExpect(status().isNotFound());
        putAs(owner, wagesUrl() + "/" + otherWage, "{\"hourlyWage\":11000}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("Y001"));
        deleteAs(owner, wagesUrl() + "/" + otherWage).andExpect(status().isNotFound());
    }

    @Test
    void wagesInClosedPeriodAreLocked() throws Exception {
        Long januaryId = wageId(createWage(null, "10320", "2026-01-01"));
        // 2026년 11월 마감
        jdbcTemplate.update("""
                INSERT INTO attendance_closings (store_id, period_start, period_end, closed_by, closed_at,
                                                 created_at, updated_at)
                VALUES (?, '2026-11-01', '2026-11-30', ?, NOW(6), NOW(6), NOW(6))
                """, storeId, owner);

        createWage(null, "11000", "2026-11-15")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Y003"));
        createWage(null, "11000", "2026-12-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.editable").value(true));

        // 1월부터 적용되는 행은 마감된 11월에도 쓰이므로 바꿀 수 없다
        getAs(owner, wagesUrl()).andExpect(jsonPath("$[1].editable").value(false));
        putAs(owner, wagesUrl() + "/" + januaryId, "{\"hourlyWage\":10500}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Y003"));
        deleteAs(owner, wagesUrl() + "/" + januaryId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Y003"));
    }

    @Test
    void memberPayProfile() throws Exception {
        getAs(owner, profileUrl(memberId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(memberId))
                .andExpect(jsonPath("$.deductionType").value("NONE"))
                .andExpect(jsonPath("$.weeklyHoliday").value(nullValue()));

        putAs(owner, profileUrl(memberId), "{\"deductionType\":\"SOCIAL_INSURANCE\",\"weeklyHoliday\":\"SUNDAY\"}")
                .andExpect(status().isOk());
        getAs(owner, profileUrl(memberId))
                .andExpect(jsonPath("$.deductionType").value("SOCIAL_INSURANCE"))
                .andExpect(jsonPath("$.weeklyHoliday").value("SUNDAY"));

        putAs(owner, profileUrl(memberId), "{\"weeklyHoliday\":\"SUNDAY\"}")
                .andExpect(status().isBadRequest());
    }

    private ResultActions createWage(Long member, String wage, String from)
            throws Exception {
        String json = "{" + (member == null ? "" : "\"memberId\":" + member + ",")
                + "\"hourlyWage\":" + wage + ",\"effectiveFrom\":\"" + from + "\"}";
        return postAs(owner, wagesUrl(), json);
    }

    private static Long wageId(ResultActions result) throws Exception {
        String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.wageId")).longValue();
    }

    private String settingsUrl() {
        return "/api/v1/stores/" + storeId + "/pay-settings";
    }

    private String wagesUrl() {
        return "/api/v1/stores/" + storeId + "/hourly-wages";
    }

    private String profileUrl(Long member) {
        return "/api/v1/stores/" + storeId + "/members/" + member + "/pay-profile";
    }
}
