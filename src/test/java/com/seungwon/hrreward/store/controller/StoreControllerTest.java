package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StoreControllerTest extends StoreApiTestSupport {

    @Test
    void createStoreMakesCreatorActiveOwner() throws Exception {
        Long ownerId = createUser();

        postAs(ownerId, "/api/v1/stores", """
                {"name":"카페 A","businessNumber":"1234567890","address":"서울시","phone":"0212345678"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.storeId").isNumber())
                .andExpect(jsonPath("$.name").value("카페 A"))
                .andExpect(jsonPath("$.role").value("OWNER"));

        getAs(ownerId, "/api/v1/me/stores")
                .andExpect(jsonPath("$[0].role").value("OWNER"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void sameBusinessNumberCanBeRegisteredTwice() throws Exception {
        // 진위 확인 전에는 유니크를 걸지 않는다 (남의 번호 선점 방지)
        String body = "{\"name\":\"매장\",\"businessNumber\":\"1234567890\"}";

        postAs(createUser(), "/api/v1/stores", body).andExpect(status().isCreated());
        postAs(createUser(), "/api/v1/stores", body).andExpect(status().isCreated());
    }

    @Test
    void invalidBusinessNumberFormatIsRejected() throws Exception {
        postAs(createUser(), "/api/v1/stores", "{\"name\":\"매장\",\"businessNumber\":\"123-45-67890\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors[0].field").value("businessNumber"));
    }

    @Test
    void myStoresShowsActiveAndPendingOnly() throws Exception {
        Long me = createUser();
        Long owner = createUser();
        Long ownStore = createStore(me);
        Long pendingStore = createStore(owner);
        Long rejectedStore = createStore(owner);
        Long leftStore = createStore(owner);

        join(me, issueCode(pendingStore, owner));
        Long rejected = join(me, issueCode(rejectedStore, owner));
        postAs(owner, membersUrl(rejectedStore) + "/" + rejected + "/reject").andExpect(status().isOk());
        addActiveEmployee(leftStore, owner, me);
        postAs(me, "/api/v1/stores/" + leftStore + "/leave").andExpect(status().isNoContent());

        getAs(me, "/api/v1/me/stores")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].storeId").value(containsInAnyOrder(
                        ownStore.intValue(), pendingStore.intValue())))
                .andExpect(jsonPath("$[?(@.storeId == " + pendingStore + ")].status").value(contains("PENDING")));
    }

    @Test
    void closedStoreIsHiddenFromMyStores() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        jdbcTemplate.update("UPDATE stores SET status = 'CLOSED' WHERE id = ?", storeId);

        getAs(owner, "/api/v1/me/stores")
                .andExpect(jsonPath("$.length()").value(0));
    }
}
