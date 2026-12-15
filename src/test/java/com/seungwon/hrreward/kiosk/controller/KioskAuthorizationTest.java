package com.seungwon.hrreward.kiosk.controller;

import com.seungwon.hrreward.global.auth.KioskCookies;
import com.seungwon.hrreward.kiosk.KioskApiTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 주체 분리 (설계 academy.md 4.1): 태블릿 자격은 태블릿 API만, 사용자 토큰은 그 밖의 API만
class KioskAuthorizationTest extends KioskApiTestSupport {

    // 기존 사용자 API 대표 경로 (매장·근무표·출퇴근·쿠폰·급여·학생)
    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/me/stores", "/api/v1/stores/{id}/schedules?from=2027-03-01&to=2027-03-07",
            "/api/v1/stores/{id}/attendances/today", "/api/v1/stores/{id}/coupons/me",
            "/api/v1/stores/{id}/students", "/api/v1/stores/{id}/student-attendance/today",
            "/api/v1/stores/{id}/kiosk-devices", "/api/v1/stores/{id}/payroll/me?month=2027-02"})
    void kioskCredentialCannotReachUserApis(String path) throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);

        mockMvc.perform(get(path.replace("{id}", storeId.toString())).cookie(new Cookie(KioskCookies.NAME, token)))
                .andExpect(status().isForbidden());
    }

    @Test
    void kioskCredentialCannotWriteUserApis() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);

        mockMvc.perform(post(studentsUrl(storeId)).cookie(new Cookie(KioskCookies.NAME, token))
                        .contentType(MediaType.APPLICATION_JSON).content(studentJson("가짜", "[]")))
                .andExpect(status().isForbidden());
    }

    @Test
    void userTokenCannotReachKioskApis() throws Exception {
        Long owner = createUser();
        createAcademy(owner);

        getAs(owner, KIOSK + "/me").andExpect(status().isForbidden());
        postAs(owner, KIOSK + "/lookup", "{\"pin\":\"5821\"}").andExpect(status().isForbidden());
    }

    @Test
    void noCredentialIsUnauthorized() throws Exception {
        kioskGet(null, "/me").andExpect(status().isUnauthorized());
        kioskGet("unknown-token", "/me").andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("D002"));
    }

    @Test
    void revokedDeviceIsRejectedOnTheNextRequest() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        AddedDevice device = addDevice(storeId, owner);
        String token = pair(device.code()).andReturn().getResponse().getCookie(KioskCookies.NAME).getValue();
        kioskGet(token, "/me").andExpect(status().isOk()).andExpect(jsonPath("$.academyName").value("한빛학원"));

        postAs(owner, devicesUrl(storeId) + "/" + device.deviceId() + "/revoke").andExpect(status().isOk());

        kioskGet(token, "/me").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("D002"));
    }

    @Test
    void closingTheAcademyDisconnectsItsTablets() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);

        jdbcTemplate.update("UPDATE stores SET status = 'CLOSED' WHERE id = ?", storeId);

        kioskGet(token, "/me").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("D002"));
    }

    @Test
    void tabletOfOneAcademyCannotUsePinsOfAnother() throws Exception {
        Long owner = createUser();
        Long academyA = createAcademy(owner);
        Long academyB = createAcademy(owner);
        String tabletA = pairedDevice(academyA, owner);
        Pupil pupilOfB = registerPupil(academyB, owner, "김민준");

        lookup(tabletA, pupilOfB.pin()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("D005"));
    }

    @Test
    void kioskWritesNeedTheCsrfHeader() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);

        mockMvc.perform(post(KIOSK + "/lookup").cookie(new Cookie(KioskCookies.NAME, token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pin\":\"5821\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A012"));
    }

    @Test
    void storeTypeAcademyOnly() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);

        postAs(owner, devicesUrl(storeId), "{\"name\":\"입구\"}").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("E008"));
    }

    @Test
    void teachersCannotManageTablets() throws Exception {
        Long owner = createUser();
        Long teacher = createUser();
        Long storeId = createAcademy(owner);
        addActiveEmployee(storeId, owner, teacher);

        postAs(teacher, devicesUrl(storeId), "{\"name\":\"입구\"}").andExpect(status().isForbidden());
        getAs(teacher, devicesUrl(storeId)).andExpect(status().isForbidden());
    }
}
