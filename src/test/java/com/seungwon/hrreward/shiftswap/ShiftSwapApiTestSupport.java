package com.seungwon.hrreward.shiftswap;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 대타 통합 테스트 공통: 요청 URL과 상태 조회
public abstract class ShiftSwapApiTestSupport extends AttendanceApiTestSupport {

    protected ResultActions openSwap(Long userId, Long storeId, Long scheduleId) throws Exception {
        return postAs(userId, schedulesUrl(storeId) + "/" + scheduleId + "/swap-requests");
    }

    protected Long openSwapOk(Long userId, Long storeId, Long scheduleId) throws Exception {
        String body = openSwap(userId, storeId, scheduleId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.swapId")).longValue();
    }

    protected ResultActions take(Long userId, Long storeId, Long swapId) throws Exception {
        return postAs(userId, swapsUrl(storeId) + "/" + swapId + "/take");
    }

    protected ResultActions cancelSwap(Long userId, Long storeId, Long swapId) throws Exception {
        return postAs(userId, swapsUrl(storeId) + "/" + swapId + "/cancel");
    }

    protected ResultActions revert(Long userId, Long storeId, Long swapId) throws Exception {
        return postAs(userId, swapsUrl(storeId) + "/" + swapId + "/revert");
    }

    protected Long assigneeOf(Long scheduleId) {
        return jdbcTemplate.queryForObject(
                "SELECT store_member_id FROM work_schedules WHERE id = ?", Long.class, scheduleId);
    }

    protected String statusOf(Long swapId) {
        return jdbcTemplate.queryForObject("SELECT status FROM shift_swap_requests WHERE id = ?", String.class, swapId);
    }

    protected static String swapsUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/swap-requests";
    }
}
