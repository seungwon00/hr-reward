package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.AcademyApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AcademySettingsControllerTest extends AcademyApiTestSupport {

    @Test
    void defaultsAreReturnedBeforeAnyChange() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);

        getAs(owner, settingsUrl(storeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinLength").value(4))
                .andExpect(jsonPath("$.retentionDaysAfterLeave").value(365))
                .andExpect(jsonPath("$.activeStudentCount").value(0))
                .andExpect(jsonPath("$.recommendSixDigitPin").value(false));
    }

    @Test
    void recommendsSixDigitPinsOverFiftyActiveStudents() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        for (int i = 0; i < 51; i++) {
            jdbcTemplate.update("""
                    INSERT INTO students (store_id, name, grade, status, pin_hmac, pin_key_version, pin_issued_at,
                                          created_by, created_at, updated_at)
                    VALUES (?, ?, 'E3', 'ACTIVE', ?, 1, NOW(6), ?, NOW(6), NOW(6))
                    """, storeId, "학생" + i, "%064d".formatted(i), owner);
        }

        getAs(owner, settingsUrl(storeId))
                .andExpect(jsonPath("$.activeStudentCount").value(51))
                .andExpect(jsonPath("$.recommendSixDigitPin").value(true));
    }

    @Test
    void consentFormCarriesVersionAndRetention() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);

        getAs(owner, "/api/v1/stores/" + storeId + "/academy-consent-form")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academyName").value("한빛학원"))
                .andExpect(jsonPath("$.consentVersion").value("2026-12-v3"))
                .andExpect(jsonPath("$.retentionDaysAfterLeave").value(365))
                .andExpect(jsonPath("$.graceDays").value(3));
    }

    @Test
    void invalidValuesAreRejected() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);

        putAs(owner, settingsUrl(storeId), """
                {"studentLateGraceMinutes":5,"studentEarlyLeaveGraceMinutes":5,"pinLength":5,
                 "kioskShowPoints":true,"retentionDaysAfterLeave":365}
                """).andExpect(status().isBadRequest());
        putAs(owner, settingsUrl(storeId), """
                {"studentLateGraceMinutes":5,"studentEarlyLeaveGraceMinutes":5,"pinLength":4,
                 "kioskShowPoints":true,"retentionDaysAfterLeave":10}
                """).andExpect(status().isBadRequest());
    }

    private static String settingsUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/academy-settings";
    }
}
