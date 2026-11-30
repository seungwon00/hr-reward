package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StoreInvitationControllerTest extends StoreApiTestSupport {

    @Test
    void issueReturnsCodeWithDefaultExpiry() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);

        postAs(owner, invitationUrl(storeId), "{\"maxUses\":10}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.matchesPattern("^[2-9A-HJKMNP-Z]{8}$")))
                .andExpect(jsonPath("$.maxUses").value(10))
                .andExpect(jsonPath("$.usedCount").value(0))
                .andExpect(jsonPath("$.expiresAt").isString());

        getAs(owner, invitationUrl(storeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxUses").value(10));
    }

    @Test
    void reissueRevokesPreviousCodeAndKeepsOneActive() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String first = issueCode(storeId, owner);

        String second = issueCode(storeId, owner);

        assertThat(second).isNotEqualTo(first);
        Integer active = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM store_invitations WHERE store_id = ? AND revoked_at IS NULL", Integer.class, storeId);
        assertThat(active).isEqualTo(1);
        postAs(createUser(), "/api/v1/stores/join", "{\"code\":\"" + first + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("I001"));
    }

    @Test
    void revokeRemovesActiveCode() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);

        deleteAs(owner, invitationUrl(storeId)).andExpect(status().isNoContent());

        getAs(owner, invitationUrl(storeId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("I004"));
        deleteAs(owner, invitationUrl(storeId)).andExpect(status().isNotFound());
        postAs(createUser(), "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(jsonPath("$.code").value("I001"));
    }

    @Test
    void managerCanManageInvitation() throws Exception {
        Long owner = createUser();
        Long manager = createUser();
        Long storeId = createStore(owner);
        addActiveManager(storeId, owner, manager);

        postAs(manager, invitationUrl(storeId), "{}").andExpect(status().isCreated());
        deleteAs(manager, invitationUrl(storeId)).andExpect(status().isNoContent());
    }

    @Test
    void invalidIssueOptionsAreRejected() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);

        postAs(owner, invitationUrl(storeId), "{\"maxUses\":0,\"expiresInDays\":31}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(2));
    }
}
