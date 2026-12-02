package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 출퇴근 권한: 본인 출퇴근·조회는 EMPLOYEE 이상, 매장 현황·기록 조회는 MANAGER 이상, 허용 시간 변경은 OWNER
class AttendanceAuthorizationTest extends AttendanceApiTestSupport {

    private static final String DAY = "?from=2030-01-07&to=2030-01-07";
    private static final String SETTINGS_JSON = "{\"lateGraceMinutes\":10,\"earlyLeaveGraceMinutes\":10}";

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long memberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        memberId = addActiveEmployee(storeId, owner, employee);
        now("2030-01-07T09:00:00");
    }

    @Test
    void employeeIsForbiddenFromManagerApis() throws Exception {
        assertForbidden(getAs(employee, attendancesUrl(storeId) + "/today"));
        assertForbidden(getAs(employee, attendancesUrl(storeId) + DAY));
        assertForbidden(getAs(employee, settingsUrl()));
        assertForbidden(patchAs(employee, settingsUrl(), SETTINGS_JSON));
    }

    @Test
    void managerCannotChangeSettings() throws Exception {
        Long manager = createUser();
        addActiveManager(storeId, owner, manager);

        getAs(manager, settingsUrl()).andExpect(status().isOk());
        assertForbidden(patchAs(manager, settingsUrl(), SETTINGS_JSON));
        assertThat(jdbcTemplate.queryForObject("SELECT late_grace_minutes FROM stores WHERE id = ?",
                Integer.class, storeId)).isEqualTo(5);
    }

    @Test
    void ownerOfAnotherStoreIsForbidden() throws Exception {
        Long otherOwner = createUser();
        createStore(otherOwner);

        assertForbidden(clockIn(otherOwner, storeId));
        assertForbidden(clockOut(otherOwner, storeId));
        assertForbidden(getAs(otherOwner, attendancesUrl(storeId) + "/me/today"));
        assertForbidden(getAs(otherOwner, attendancesUrl(storeId) + "/me" + DAY));
        assertForbidden(getAs(otherOwner, attendancesUrl(storeId) + "/today"));
        assertForbidden(getAs(otherOwner, attendancesUrl(storeId) + DAY));
        assertForbidden(patchAs(otherOwner, settingsUrl(), SETTINGS_JSON));
    }

    @Test
    void pendingAndLeftMembersCannotClockIn() throws Exception {
        Long applicant = createUser();
        join(applicant, issueCode(storeId, owner));
        assertForbidden(clockIn(applicant, storeId));

        postAs(employee, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isNoContent());
        assertForbidden(clockIn(employee, storeId));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attendance_records", Integer.class)).isZero();
    }

    @Test
    void memberOfAnotherStoreIsNotFound() throws Exception {
        Long otherOwner = createUser();
        Long otherStoreId = createStore(otherOwner);

        getAs(otherOwner, attendancesUrl(otherStoreId) + DAY + "&memberId=" + memberId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));
    }

    @Test
    void otherStoreRecordsAreNotListed() throws Exception {
        clockInOk(employee, storeId);
        Long otherOwner = createUser();
        Long otherStoreId = createStore(otherOwner);

        getAs(otherOwner, attendancesUrl(otherStoreId) + "/today")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private String settingsUrl() {
        return "/api/v1/stores/" + storeId + "/attendance-settings";
    }

    private static void assertForbidden(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
    }
}
