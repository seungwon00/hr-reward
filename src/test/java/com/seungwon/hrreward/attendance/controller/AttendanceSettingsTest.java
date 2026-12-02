package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AttendanceSettingsTest extends StoreApiTestSupport {

    @Test
    void ownerReadsDefaultsAndChangesGrace() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String url = "/api/v1/stores/" + storeId + "/attendance-settings";

        getAs(owner, url)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lateGraceMinutes").value(5))
                .andExpect(jsonPath("$.earlyLeaveGraceMinutes").value(5));
        patchAs(owner, url, "{\"lateGraceMinutes\":10,\"earlyLeaveGraceMinutes\":0}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lateGraceMinutes").value(10))
                .andExpect(jsonPath("$.earlyLeaveGraceMinutes").value(0));
        getAs(owner, url).andExpect(jsonPath("$.lateGraceMinutes").value(10));
    }

    @Test
    void graceMustBeBetweenZeroAndSixty() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String url = "/api/v1/stores/" + storeId + "/attendance-settings";

        patchAs(owner, url, "{\"lateGraceMinutes\":61,\"earlyLeaveGraceMinutes\":5}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        patchAs(owner, url, "{\"lateGraceMinutes\":5,\"earlyLeaveGraceMinutes\":-1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        patchAs(owner, url, "{\"lateGraceMinutes\":5}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }
}
