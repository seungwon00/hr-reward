package com.seungwon.hrreward.attendance;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 출퇴근 통합 테스트: 시계를 옮겨 가며 지각·결근·미퇴근을 검증한다
@Import(MutableClockTestConfig.class)
public abstract class AttendanceApiTestSupport extends StoreApiTestSupport {

    @Autowired
    protected MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    protected void now(String localDateTime) {
        clock.setNow(LocalDateTime.parse(localDateTime));
    }

    protected ResultActions clockIn(Long userId, Long storeId) throws Exception {
        return postAs(userId, attendancesUrl(storeId) + "/clock-in");
    }

    protected ResultActions clockOut(Long userId, Long storeId) throws Exception {
        return postAs(userId, attendancesUrl(storeId) + "/clock-out");
    }

    protected Long clockInOk(Long userId, Long storeId) throws Exception {
        String body = clockIn(userId, storeId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.attendanceId")).longValue();
    }

    protected static String attendancesUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/attendances";
    }
}
