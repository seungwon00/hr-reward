package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StoreMemberControllerTest extends StoreApiTestSupport {

    @Test
    void listMembersFilteredByStatus() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        Long applicant = createUser();
        join(applicant, issueCode(storeId, owner));

        getAs(owner, membersUrl(storeId) + "?status=PENDING")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].userId").value(applicant))
                .andExpect(jsonPath("$[0].name").isString())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
        getAs(owner, membersUrl(storeId))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void managerCanApproveAndReject() throws Exception {
        Long owner = createUser();
        Long manager = createUser();
        Long storeId = createStore(owner);
        addActiveManager(storeId, owner, manager);
        Long first = join(createUser(), issueCode(storeId, manager));
        Long second = join(createUser(), issueCode(storeId, manager));

        postAs(manager, membersUrl(storeId) + "/" + first + "/approve")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.approvedAt").isString());
        postAs(manager, membersUrl(storeId) + "/" + second + "/reject")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        postAs(manager, membersUrl(storeId) + "/" + first + "/approve")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("M001"));
    }

    @Test
    void ownerCanAssignAndRevokeManager() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        Long memberId = addActiveEmployee(storeId, owner, createUser());

        patchAs(owner, membersUrl(storeId) + "/" + memberId + "/role", "{\"role\":\"MANAGER\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"));
        patchAs(owner, membersUrl(storeId) + "/" + memberId + "/role", "{\"role\":\"EMPLOYEE\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));
        patchAs(owner, membersUrl(storeId) + "/" + memberId + "/role", "{\"role\":\"OWNER\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("M003"));
    }

    @Test
    void managerCanResignEmployeeButNotOwner() throws Exception {
        Long owner = createUser();
        Long manager = createUser();
        Long storeId = createStore(owner);
        addActiveManager(storeId, owner, manager);
        Long employee = addActiveEmployee(storeId, owner, createUser());
        Long ownerMemberId = jdbcTemplate.queryForObject(
                "SELECT id FROM store_members WHERE store_id = ? AND user_id = ?", Long.class, storeId, owner);

        postAs(manager, membersUrl(storeId) + "/" + employee + "/resign")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LEFT"));
        postAs(manager, membersUrl(storeId) + "/" + ownerMemberId + "/resign")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("M002"));
    }

    @Test
    void ownerCanResignManager() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        Long manager = addActiveManager(storeId, owner, createUser());

        postAs(owner, membersUrl(storeId) + "/" + manager + "/resign")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LEFT"));
    }

    @Test
    void managerCannotResignAnotherManager() throws Exception {
        Long owner = createUser();
        Long manager = createUser();
        Long storeId = createStore(owner);
        Long managerMemberId = addActiveManager(storeId, owner, manager);
        Long otherManager = addActiveManager(storeId, owner, createUser());

        postAs(manager, membersUrl(storeId) + "/" + otherManager + "/resign")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
        // 자기 자신도 같은 역할이므로 이 API로는 불가 (본인은 /leave 사용)
        postAs(manager, membersUrl(storeId) + "/" + managerMemberId + "/resign")
                .andExpect(status().isForbidden());

        assertThat(memberStatus(otherManager)).isEqualTo("ACTIVE");
        assertThat(memberStatus(managerMemberId)).isEqualTo("ACTIVE");
    }

    @Test
    void employeeCanLeaveButOwnerCannot() throws Exception {
        Long owner = createUser();
        Long employee = createUser();
        Long storeId = createStore(owner);
        addActiveEmployee(storeId, owner, employee);

        postAs(employee, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isNoContent());
        // 나간 뒤에는 소속이 아니므로 다시 나갈 수 없다
        postAs(employee, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isForbidden());

        postAs(owner, "/api/v1/stores/" + storeId + "/leave")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("M002"));
    }

    @Test
    void memberOfAnotherStoreIsNotFound() throws Exception {
        Long ownerA = createUser();
        Long storeA = createStore(ownerA);
        Long ownerB = createUser();
        Long storeB = createStore(ownerB);
        Long memberOfB = join(createUser(), issueCode(storeB, ownerB));

        // 매장 A 권한으로 매장 B의 memberId를 지정해도 처리되지 않는다
        postAs(ownerA, membersUrl(storeA) + "/" + memberOfB + "/approve")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));
    }

    private String memberStatus(Long memberId) {
        return jdbcTemplate.queryForObject("SELECT status FROM store_members WHERE id = ?", String.class, memberId);
    }
}
