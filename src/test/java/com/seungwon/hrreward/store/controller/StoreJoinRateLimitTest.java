package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 초대 코드 무작위 대입 제한(#12): 없는 코드(I004)만 사용자별(10/1시간)·IP별(30/1시간)로 센다
class StoreJoinRateLimitTest extends StoreApiTestSupport {

    private static final String UNKNOWN = "{\"code\":\"NOPE2345\"}";

    @Test
    void tenUnknownCodesBlockThatUserEvenWithValidCode() throws Exception {
        Long owner = createUser();
        String code = issueCode(createStore(owner), owner);
        Long user = createUser();
        failTimes(user, 10);

        joinWith(user, code)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("C008"))
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        // 다른 사용자는 영향 없음
        joinWith(createUser(), code).andExpect(status().isCreated());
    }

    @Test
    void existingButUnusableCodesAndSuccessAreNotCounted() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);
        Long member = createUser();
        Long other = createUser();

        joinWith(member, code).andExpect(status().isCreated());
        for (int i = 0; i < 12; i++) {
            joinWith(member, code).andExpect(jsonPath("$.code").value("M004")); // 이미 신청함
        }
        deleteAs(owner, invitationUrl(storeId)).andExpect(status().isNoContent());
        for (int i = 0; i < 12; i++) {
            joinWith(other, code).andExpect(jsonPath("$.code").value("I001")); // 폐기된 코드
        }

        // 위 실패·성공은 세지 않았으므로 두 사용자 모두 없는 코드 10번까지는 그대로 I004
        for (Long user : new Long[]{member, other}) {
            failTimes(user, 10);
            postAs(user, "/api/v1/stores/join", UNKNOWN).andExpect(status().isTooManyRequests());
        }
    }

    @Test
    void ipIsLimitedAcrossUsers() throws Exception {
        for (int i = 0; i < 3; i++) {
            failTimes(createUser(), 10);
        }

        postAs(createUser(), "/api/v1/stores/join", UNKNOWN).andExpect(status().isTooManyRequests());
        postAsFrom("198.51.100.9", createUser(), "/api/v1/stores/join", UNKNOWN)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("I004"));
    }

    private void failTimes(Long user, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            postAs(user, "/api/v1/stores/join", UNKNOWN)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("I004"));
        }
    }

    private ResultActions joinWith(Long user, String code) throws Exception {
        return postAs(user, "/api/v1/stores/join", "{\"code\":\"" + code + "\"}");
    }
}
