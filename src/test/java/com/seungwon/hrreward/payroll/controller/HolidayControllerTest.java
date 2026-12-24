package com.seungwon.hrreward.payroll.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HolidayControllerTest extends StoreApiTestSupport {

    @Test
    void returnsHolidaysOfTheYearWithSubstituteFlagAndLastDataYear() throws Exception {
        Long user = createUser();

        getAs(user, "/api/v1/holidays?year=2026")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2026))
                .andExpect(jsonPath("$.lastDataYear").value(2027))
                .andExpect(jsonPath("$.holidays", hasSize(22)))
                .andExpect(jsonPath("$.holidays[0].date").value("2026-01-01"))
                .andExpect(jsonPath("$.holidays[0].name").value("신정"))
                .andExpect(jsonPath("$.holidays[0].substitute").value(false))
                // 3·1절(일) 다음 날 대체공휴일
                .andExpect(jsonPath("$.holidays[5].date").value("2026-03-02"))
                .andExpect(jsonPath("$.holidays[5].substitute").value(true))
                .andExpect(jsonPath("$.holidays[21].date").value("2026-12-25"));

        getAs(user, "/api/v1/holidays?year=2027")
                .andExpect(jsonPath("$.holidays", hasSize(24)))
                .andExpect(jsonPath("$.holidays[23].date").value("2027-12-27"))
                .andExpect(jsonPath("$.holidays[23].name").value("대체공휴일(기독탄신일)"))
                .andExpect(jsonPath("$.holidays[23].substitute").value(true));
    }

    @Test
    void yearWithoutDataIsEmptyButStillTellsTheLastDataYear() throws Exception {
        Long user = createUser();

        getAs(user, "/api/v1/holidays?year=2025")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holidays", hasSize(0)))
                .andExpect(jsonPath("$.lastDataYear").value(2027));
    }

    @Test
    void rejectsYearOutOfRangeAndAnonymousRequests() throws Exception {
        Long user = createUser();

        getAs(user, "/api/v1/holidays?year=1999")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        mockMvc.perform(get("/api/v1/holidays?year=2026")).andExpect(status().isUnauthorized());
    }
}
