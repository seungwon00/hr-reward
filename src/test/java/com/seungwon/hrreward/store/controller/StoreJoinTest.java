package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StoreJoinTest extends StoreApiTestSupport {

    @Test
    void joinCreatesPendingEmployeeAndCountsUse() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);

        postAs(createUser(), "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.storeId").value(storeId))
                .andExpect(jsonPath("$.storeType").value("STORE"))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertThat(usedCount(code)).isEqualTo(1);
    }

    @Test
    void pendingOrActiveMemberCannotJoinAgainAndUseIsNotCounted() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);
        Long user = createUser();
        join(user, code);

        postAs(user, "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("M004"));
        postAs(owner, "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(jsonPath("$.code").value("M004"));

        assertThat(usedCount(code)).isEqualTo(1);
    }

    @Test
    void rejectedUserCanReapplyAsEmployee() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);
        Long user = createUser();
        Long memberId = join(user, code);
        postAs(owner, membersUrl(storeId) + "/" + memberId + "/reject").andExpect(status().isOk());

        postAs(user, "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberId").value(memberId))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void unknownCodeIsNotFound() throws Exception {
        postAs(createUser(), "/api/v1/stores/join", "{\"code\":\"NOPE2345\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("I004"));
    }

    @Test
    void expiredCodeIsRejected() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);
        jdbcTemplate.update("UPDATE store_invitations SET expires_at = NOW(6) - INTERVAL 1 SECOND WHERE code = ?", code);

        postAs(createUser(), "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("I002"));
    }

    @Test
    void exhaustedCodeIsRejected() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner, "{\"maxUses\":1}");
        join(createUser(), code);

        postAs(createUser(), "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("I003"));
    }

    @Test
    void closedStoreCannotBeJoined() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);
        jdbcTemplate.update("UPDATE stores SET status = 'CLOSED' WHERE id = ?", storeId);

        postAs(createUser(), "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("S003"));
    }

    private int usedCount(String code) {
        return jdbcTemplate.queryForObject("SELECT used_count FROM store_invitations WHERE code = ?", Integer.class, code);
    }
}
