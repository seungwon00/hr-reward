package com.seungwon.hrreward.kiosk.controller;

import com.seungwon.hrreward.global.auth.KioskCookies;
import com.seungwon.hrreward.kiosk.KioskApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 태블릿 추가·연결 (설계 academy.md 4.2): 연결 코드는 10분·1회용·해시 저장, 자격은 HttpOnly 쿠키
class KioskPairingTest extends KioskApiTestSupport {

    @Test
    void pairingIssuesAnHttpOnlyCookieScopedToKioskApis() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        AddedDevice device = addDevice(storeId, owner);

        MockHttpServletResponse response = pair(device.code())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.academyName").value("한빛학원"))
                .andExpect(jsonPath("$.deviceName").value("입구 태블릿"))
                .andExpect(jsonPath("$.pinLength").value(4))
                .andReturn().getResponse();

        String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).startsWith(KioskCookies.NAME + "=")
                .contains("Path=/api/v1/kiosk", "HttpOnly", "SameSite=Strict", "Max-Age=31536000");
        // 연결 코드·자격 원문은 저장하지 않는다
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM kiosk_devices WHERE id = ?", device.deviceId()))
                .containsEntry("status", "ACTIVE")
                .containsEntry("pairing_code_hash", null)
                .doesNotContainValue(device.code())
                .doesNotContainValue(response.getCookie(KioskCookies.NAME).getValue());
    }

    @Test
    void pairingCodeWorksOnlyOnce() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        AddedDevice device = addDevice(storeId, owner);
        pair(device.code()).andExpect(status().isOk());

        pair(device.code()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("D001"));
    }

    @Test
    void pairingCodeExpiresAfterTenMinutes() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        AddedDevice device = addDevice(storeId, owner);

        now(TODAY + "T10:10:00");

        pair(device.code()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("D001"));
    }

    @Test
    void codeIgnoresCaseAndHyphens() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String code = addDevice(storeId, owner).code();

        pair(code.substring(0, 4).toLowerCase() + "-" + code.substring(4)).andExpect(status().isOk());
    }

    @Test
    void wrongCodesAreLimitedPerIp() throws Exception {
        for (int i = 0; i < 10; i++) {
            pair("WRONG" + i).andExpect(status().isBadRequest());
        }
        pair("WRONG10").andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    void reissuingTheCodeDisconnectsTheOldCredential() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        AddedDevice device = addDevice(storeId, owner);
        String oldToken = pair(device.code()).andReturn().getResponse().getCookie(KioskCookies.NAME).getValue();

        String body = postAs(owner, devicesUrl(storeId) + "/" + device.deviceId() + "/pairing-code")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.device.status").value("PAIRING"))
                .andReturn().getResponse().getContentAsString();
        kioskGet(oldToken, "/me").andExpect(status().isUnauthorized());

        String newCode = com.jayway.jsonpath.JsonPath.read(body, "$.pairingCode");
        String newToken = pair(newCode).andExpect(status().isOk())
                .andReturn().getResponse().getCookie(KioskCookies.NAME).getValue();
        kioskGet(newToken, "/me").andExpect(status().isOk());
    }

    @Test
    void revokedTabletCannotBePairedAgain() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        AddedDevice device = addDevice(storeId, owner);
        postAs(owner, devicesUrl(storeId) + "/" + device.deviceId() + "/revoke").andExpect(status().isOk());

        pair(device.code()).andExpect(status().isBadRequest());
        postAs(owner, devicesUrl(storeId) + "/" + device.deviceId() + "/pairing-code")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("D008"));
    }

    @Test
    void managerSeesTabletsWithLastSeen() throws Exception {
        Long owner = createUser();
        Long manager = createUser();
        Long storeId = createAcademy(owner);
        addActiveManager(storeId, owner, manager);
        String token = pairedDevice(storeId, manager);
        addDevice(storeId, manager);

        now(TODAY + "T10:05:00");
        kioskGet(token, "/me").andExpect(status().isOk());

        getAs(manager, devicesUrl(storeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].lastSeenAt").value(TODAY + "T10:05:00"))
                .andExpect(jsonPath("$[1].status").value("PAIRING"))
                .andExpect(jsonPath("$[1].pairingExpiresAt").value(TODAY + "T10:10:00"));
    }

    @Test
    void otherAcademysTabletIsNotFound() throws Exception {
        Long owner = createUser();
        Long other = createUser();
        Long storeId = createAcademy(owner);
        Long otherStore = createAcademy(other);
        AddedDevice device = addDevice(storeId, owner);

        postAs(other, devicesUrl(otherStore) + "/" + device.deviceId() + "/revoke")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("D004"));
    }
}
