package com.seungwon.hrreward.attendance;

import com.jayway.jsonpath.JsonPath;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 출퇴근 기록 수정 통합 테스트 공통
public abstract class CorrectionApiTestSupport extends AttendanceApiTestSupport {

    // 출근 ~ 퇴근 버튼을 차례로 누른 기록 (clockOut이 null이면 퇴근하지 않음)
    protected Long punch(Long userId, Long storeId, String clockIn, String clockOut) throws Exception {
        now(clockIn);
        Long id = clockInOk(userId, storeId);
        if (clockOut != null) {
            now(clockOut);
            clockOut(userId, storeId).andExpect(status().isOk());
        }
        return id;
    }

    protected ResultActions correct(Long userId, Long storeId, Long recordId, String clockIn, String clockOut)
            throws Exception {
        return correct(userId, storeId, recordId, clockIn, clockOut, null);
    }

    protected ResultActions correct(Long userId, Long storeId, Long recordId, String clockIn, String clockOut,
                                    String reasonCode) throws Exception {
        return patchAs(userId, attendancesUrl(storeId) + "/records/" + recordId,
                "{\"clockInAt\":\"" + clockIn + "\",\"clockOutAt\":\"" + clockOut + "\""
                        + (reasonCode != null ? ",\"reasonCode\":\"" + reasonCode + "\"" : "") + "}");
    }

    protected ResultActions add(Long userId, Long storeId, Long memberId, Long scheduleId, String clockIn,
                                String clockOut) throws Exception {
        return postAs(userId, attendancesUrl(storeId) + "/records",
                "{" + (memberId != null ? "\"memberId\":" + memberId + "," : "")
                        + (scheduleId != null ? "\"scheduleId\":" + scheduleId + "," : "")
                        + "\"clockInAt\":\"" + clockIn + "\",\"clockOutAt\":\"" + clockOut + "\"}");
    }

    protected ResultActions revert(Long userId, Long storeId, Long recordId) throws Exception {
        return postAs(userId, attendancesUrl(storeId) + "/records/" + recordId + "/revert");
    }

    protected ResultActions history(Long userId, Long storeId, Long recordId) throws Exception {
        return getAs(userId, attendancesUrl(storeId) + "/records/" + recordId + "/history");
    }

    protected ResultActions approve(Long userId, Long storeId, Long requestId) throws Exception {
        return postAs(userId, attendancesUrl(storeId) + "/correction-requests/" + requestId + "/approve");
    }

    protected ResultActions reject(Long userId, Long storeId, Long requestId) throws Exception {
        return postAs(userId, attendancesUrl(storeId) + "/correction-requests/" + requestId + "/reject",
                "{\"note\":\"근무표와 달라요\"}");
    }

    protected ResultActions cancel(Long userId, Long storeId, Long requestId) throws Exception {
        return postAs(userId, attendancesUrl(storeId) + "/me/correction-requests/" + requestId + "/cancel");
    }

    protected ResultActions pending(Long userId, Long storeId) throws Exception {
        return getAs(userId, attendancesUrl(storeId) + "/correction-requests");
    }

    protected void setCorrectionMode(Long ownerId, Long storeId, String mode) throws Exception {
        patchAs(ownerId, "/api/v1/stores/" + storeId + "/attendance-settings",
                "{\"lateGraceMinutes\":5,\"earlyLeaveGraceMinutes\":5,\"correctionMode\":\"" + mode + "\"}")
                .andExpect(status().isOk());
    }

    protected static Long requestIdOf(ResultActions result) throws Exception {
        return longAt(result, "$.request.requestId");
    }

    protected static Long longAt(ResultActions result, String path) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    protected static String closingsUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/attendance-closings";
    }
}
