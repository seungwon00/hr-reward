package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// storeAuth(@PreAuthorize): 매장 소속 + 역할 이상이 아니면 403 C005, 다른 매장 데이터에는 접근할 수 없다
class StoreAuthorizationTest extends StoreApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long pendingMemberId;
    private Long employeeMemberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employeeMemberId = addActiveEmployee(storeId, owner, createUser());
        pendingMemberId = join(createUser(), issueCode(storeId, owner));
    }

    @Test
    void ownerOfAnotherStoreIsForbiddenEverywhere() throws Exception {
        Long otherOwner = createUser();
        createStore(otherOwner);

        assertManagerApisForbidden(otherOwner);
        assertForbidden(patchAs(otherOwner, memberUrl(employeeMemberId) + "/role", "{\"role\":\"MANAGER\"}"));
        assertForbidden(postAs(otherOwner, "/api/v1/stores/" + storeId + "/leave"));

        // 거부된 요청은 아무것도 바꾸지 않는다
        assertThat(memberStatus(pendingMemberId)).isEqualTo("PENDING");
        assertThat(memberStatus(employeeMemberId)).isEqualTo("ACTIVE");
    }

    @Test
    void employeeIsForbiddenFromManagerApis() throws Exception {
        Long employee = createUser();
        addActiveEmployee(storeId, owner, employee);

        assertManagerApisForbidden(employee);
        assertForbidden(patchAs(employee, memberUrl(employeeMemberId) + "/role", "{\"role\":\"MANAGER\"}"));
    }

    @Test
    void managerIsForbiddenFromRoleChange() throws Exception {
        Long manager = createUser();
        addActiveManager(storeId, owner, manager);

        assertForbidden(patchAs(manager, memberUrl(employeeMemberId) + "/role", "{\"role\":\"MANAGER\"}"));
    }

    @Test
    void pendingApplicantHasNoStorePermission() throws Exception {
        Long applicant = jdbcTemplate.queryForObject(
                "SELECT user_id FROM store_members WHERE id = ?", Long.class, pendingMemberId);

        assertManagerApisForbidden(applicant);
        assertForbidden(postAs(applicant, "/api/v1/stores/" + storeId + "/leave"));
    }

    @Test
    void nonExistentStoreIsForbiddenNotNotFound() throws Exception {
        // 매장 존재 여부를 드러내지 않는다
        assertForbidden(getAs(owner, membersUrl(999_999L)));
        assertForbidden(getAs(owner, invitationUrl(999_999L)));
    }

    private void assertManagerApisForbidden(Long userId) throws Exception {
        assertForbidden(getAs(userId, invitationUrl(storeId)));
        assertForbidden(postAs(userId, invitationUrl(storeId), "{}"));
        assertForbidden(deleteAs(userId, invitationUrl(storeId)));
        assertForbidden(getAs(userId, membersUrl(storeId)));
        assertForbidden(postAs(userId, memberUrl(pendingMemberId) + "/approve"));
        assertForbidden(postAs(userId, memberUrl(pendingMemberId) + "/reject"));
        assertForbidden(postAs(userId, memberUrl(employeeMemberId) + "/resign"));
    }

    private static void assertForbidden(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
    }

    private String memberUrl(Long memberId) {
        return membersUrl(storeId) + "/" + memberId;
    }

    private String memberStatus(Long memberId) {
        return jdbcTemplate.queryForObject("SELECT status FROM store_members WHERE id = ?", String.class, memberId);
    }
}
