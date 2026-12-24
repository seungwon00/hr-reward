package com.seungwon.hrreward.guardian.controller;

import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 연결 코드 무작위 대입 제한 (설계 7.3): 맞지 않는 코드(G001)만 사용자별 10/1시간·IP별 30/1시간으로 센다.
// 이미 연결(G002)·성공은 세지 않는다
class GuardianLinkRateLimitTest extends GuardianApiTestSupport {

    private static final String WRONG = "ABCDEFGH23";

    @Test
    void tenWrongCodesBlockThatUserEvenWithAValidCode() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        String code = issueLinkCode(storeId, owner, studentId);
        Long guardian = createUser();
        failTimes(guardian, 10);

        linkWith(guardian, code)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"))
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        linkWith(createUser(), code).andExpect(status().isCreated());
    }

    @Test
    void alreadyLinkedAndSuccessAreNotCounted() throws Exception {
        Long owner = createUser();
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        Long guardian = linkedGuardian(storeId, owner, studentId);
        String code = issueLinkCode(storeId, owner, studentId);
        for (int i = 0; i < 12; i++) {
            linkWith(guardian, code).andExpect(jsonPath("$.code").value("G002"));
        }

        failTimes(guardian, 10);
        linkWith(guardian, WRONG).andExpect(status().isTooManyRequests());
    }

    @Test
    void ipIsLimitedAcrossUsers() throws Exception {
        for (int i = 0; i < 3; i++) {
            failTimes(createUser(), 10);
        }

        linkWith(createUser(), WRONG).andExpect(status().isTooManyRequests());
        postAsFrom("198.51.100.9", createUser(), GUARDIAN + "/links", "{\"code\":\"" + WRONG + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("G001"));
    }

    private void failTimes(Long user, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            linkWith(user, WRONG).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("G001"));
        }
    }
}
