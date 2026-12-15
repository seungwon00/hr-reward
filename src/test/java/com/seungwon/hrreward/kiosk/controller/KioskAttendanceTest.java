package com.seungwon.hrreward.kiosk.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.kiosk.KioskApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 태블릿 PIN 등원·하원 (설계 academy.md 5.1·7.1). 오늘은 2027-03-02(화) 10시
class KioskAttendanceTest extends KioskApiTestSupport {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void pinTogglesCheckInAndCheckOut() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");

        lookup(token, pupil.pin()).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.studentName").value("김민준"))
                .andExpect(jsonPath("$.action").value("CHECK_IN"))
                .andExpect(jsonPath("$.expiresInSeconds").value(30));
        tap(token, pupil.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.studentName").value("김민준"))
                .andExpect(jsonPath("$.action").value("CHECK_IN"))
                .andExpect(jsonPath("$.at").value(TODAY + "T10:00:00"));
        assertThat(openVisits(pupil.studentId())).isEqualTo(1);

        now(TODAY + "T11:30:00");
        lookup(token, pupil.pin()).andExpect(jsonPath("$.action").value("CHECK_OUT"));
        tap(token, pupil.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("CHECK_OUT"))
                .andExpect(jsonPath("$.at").value(TODAY + "T11:30:00"));

        assertThat(openVisits(pupil.studentId())).isZero();
        assertThat(jdbcTemplate.queryForMap("SELECT * FROM student_visits WHERE student_id = ?", pupil.studentId()))
                .containsEntry("source", "KIOSK")
                .containsEntry("presence_method", "KIOSK_PIN");
    }

    @Test
    void samePinWithinTwoMinutesOfCheckInOnlySaysJustArrived() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        tap(token, pupil.pin()).andExpect(status().isOk());

        now(TODAY + "T10:01:59");
        lookup(token, pupil.pin()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("D007"));

        now(TODAY + "T10:02:00");
        lookup(token, pupil.pin()).andExpect(status().isOk()).andExpect(jsonPath("$.action").value("CHECK_OUT"));
        assertThat(visits(pupil.studentId())).isEqualTo(1);
    }

    @Test
    void sameConfirmIdTwiceRecordsOnce() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        String confirmId = lookupOk(token, pupil.pin());

        confirm(token, confirmId).andExpect(status().isOk());
        confirm(token, confirmId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("D006"));

        assertThat(visits(pupil.studentId())).isEqualTo(1);
    }

    @Test
    void confirmIdBelongsToTheTabletThatAsked() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String tabletA = pairedDevice(storeId, owner);
        String tabletB = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        String confirmId = lookupOk(tabletA, pupil.pin());

        confirm(tabletB, confirmId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("D006"));
        assertThat(visits(pupil.studentId())).isZero();
    }

    @Test
    void cancelRecordsNothing() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");

        cancel(token, lookupOk(token, pupil.pin())).andExpect(status().isNoContent());

        assertThat(visits(pupil.studentId())).isZero();
    }

    @Test
    void threeDenialsSuspendThatStudentsPinForTenMinutes() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        Pupil other = registerPupil(storeId, owner, "이서연");

        for (int i = 0; i < 3; i++) {
            cancel(token, lookupOk(token, pupil.pin())).andExpect(status().isNoContent());
        }

        // 정지된 PIN도 이유 없이 D005 (다른 학생은 그대로)
        lookup(token, pupil.pin()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("D005"));
        lookup(token, other.pin()).andExpect(status().isOk());
        Long ttl = redisTemplate.getExpire("kiosk:suspend:" + pupil.studentId());
        assertThat(ttl).isBetween(Duration.ofMinutes(9).toSeconds(), Duration.ofMinutes(10).toSeconds());
    }

    @Test
    void wrongPinsAreLimitedPerTablet() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        String wrong = pupil.pin().equals("5821") ? "5822" : "5821";

        for (int i = 0; i < 5; i++) {
            lookup(token, wrong).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("D005"));
        }
        // 1분 5회를 넘으면 맞는 PIN도 잠시 기다린다
        lookup(token, pupil.pin()).andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        // 다른 태블릿은 영향 없음
        String otherTablet = pairedDevice(storeId, owner);
        lookup(otherTablet, pupil.pin()).andExpect(status().isOk());
    }

    @Test
    void correctPinDoesNotCountAsFailure() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");

        for (int i = 0; i < 6; i++) {
            String confirmId = lookupOk(token, pupil.pin());
            cancel(token, confirmId);
            redisTemplate.delete("kiosk:suspend:" + pupil.studentId());
        }
    }

    @Test
    void dailyFailureLimitLocksTheTabletUntilUnlocked() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        AddedDevice device = addDevice(storeId, owner);
        String token = pair(device.code()).andReturn().getResponse()
                .getCookie(com.seungwon.hrreward.global.auth.KioskCookies.NAME).getValue();
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        // 하루 50회 실패가 이미 쌓였다 (1분·1시간 제한 때문에 테스트에서 직접 채운다)
        redisTemplate.opsForValue().set(dailyFailureKey(device.deviceId()), "50", Duration.ofHours(1));

        lookup(token, pupil.pin()).andExpect(status().isLocked()).andExpect(jsonPath("$.code").value("D003"));
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM kiosk_devices WHERE id = ?", String.class,
                device.deviceId())).isEqualTo("LOCKED");
        kioskGet(token, "/me").andExpect(status().isLocked());
        getAs(owner, devicesUrl(storeId)).andExpect(jsonPath("$[0].status").value("LOCKED"))
                .andExpect(jsonPath("$[0].lockedAt").value(TODAY + "T10:00:00"));

        postAs(owner, devicesUrl(storeId) + "/" + device.deviceId() + "/unlock").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        kioskGet(token, "/me").andExpect(status().isOk());
        lookup(token, pupil.pin()).andExpect(status().isOk());
        postAs(owner, devicesUrl(storeId) + "/" + device.deviceId() + "/unlock")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("D008"));
    }

    @Test
    void forgottenCheckOutIsClosedAtTheNextPin() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        tap(token, pupil.pin()).andExpect(status().isOk());

        // 다음 날: 하원하지 않은 어제 방문이 있어도 등원
        now("2027-03-03T15:00:00");
        lookup(token, pupil.pin()).andExpect(jsonPath("$.action").value("CHECK_IN"));
        tap(token, pupil.pin()).andExpect(status().isOk()).andExpect(jsonPath("$.action").value("CHECK_IN"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT missed_check_out_at FROM student_visits WHERE student_id = ? ORDER BY id LIMIT 1
                """, String.class, pupil.studentId())).startsWith(TODAY + " 23:59");
        assertThat(openVisits(pupil.studentId())).isEqualTo(1);
    }

    @Test
    void leftStudentsPinNoLongerWorks() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        postAs(owner, studentsUrl(storeId) + "/" + pupil.studentId() + "/leave").andExpect(status().isOk());

        lookup(token, pupil.pin()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("D005"));
    }

    @Test
    void reissuedPinReplacesTheOldOne() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);
        Pupil pupil = registerPupil(storeId, owner, "김민준");
        String body = postAs(owner, studentsUrl(storeId) + "/" + pupil.studentId() + "/pin")
                .andReturn().getResponse().getContentAsString();
        String newPin = JsonPath.read(body, "$.pin");

        if (!newPin.equals(pupil.pin())) {
            lookup(token, pupil.pin()).andExpect(status().isBadRequest());
        }
        lookup(token, newPin).andExpect(status().isOk());
    }

    @Test
    void invalidPinFormatIsRejectedWithoutCounting() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        String token = pairedDevice(storeId, owner);

        for (int i = 0; i < 6; i++) {
            lookup(token, "12a4").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
        }
    }

    private static String dailyFailureKey(Long deviceId) {
        return "rl:kiosk_pin_failure_device_day:" + SecureTokens.sha256("device:" + deviceId);
    }
}
