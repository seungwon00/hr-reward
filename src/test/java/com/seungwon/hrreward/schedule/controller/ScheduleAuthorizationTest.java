package com.seungwon.hrreward.schedule.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 근무 일정 권한: 관리 API는 MANAGER 이상, 내 일정은 EMPLOYEE 이상.
// 자기 매장 경로로 다른 매장의 scheduleId·memberId에 접근하면 존재 여부를 드러내지 않고 404
class ScheduleAuthorizationTest extends StoreApiTestSupport {

    private static final String WEEK = "?from=2030-01-07&to=2030-01-13";
    private static final String UPDATE_JSON = "{\"startAt\":\"2030-01-07T10:00:00\",\"endAt\":\"2030-01-07T19:00:00\",\"breakMinutes\":60}";

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long employeeMemberId;
    private Long scheduleId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        employeeMemberId = addActiveEmployee(storeId, owner, employee);
        scheduleId = createSchedule(owner, storeId, employeeMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");
    }

    @Test
    void employeeIsForbiddenFromManagerApis() throws Exception {
        assertManagerApisForbidden(employee);
        getAs(employee, schedulesUrl(storeId) + "/me" + WEEK).andExpect(status().isOk());
    }

    @Test
    void ownerOfAnotherStoreIsForbidden() throws Exception {
        Long otherOwner = createUser();
        createStore(otherOwner);

        assertManagerApisForbidden(otherOwner);
        assertForbidden(getAs(otherOwner, schedulesUrl(storeId) + "/me" + WEEK));
        assertScheduleUnchanged();
    }

    @Test
    void pendingApplicantCannotSeeOwnSchedules() throws Exception {
        Long applicant = createUser();
        join(applicant, issueCode(storeId, owner));

        assertForbidden(getAs(applicant, schedulesUrl(storeId) + "/me" + WEEK));
    }

    @Test
    void scheduleOfAnotherStoreIsNotFound() throws Exception {
        Long otherOwner = createUser();
        Long otherStoreId = createStore(otherOwner);
        String foreignScheduleUrl = schedulesUrl(otherStoreId) + "/" + scheduleId;

        putAs(otherOwner, foreignScheduleUrl, UPDATE_JSON)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("W001"));
        deleteAs(otherOwner, foreignScheduleUrl)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("W001"));
        assertScheduleUnchanged();
    }

    @Test
    void memberOfAnotherStoreIsNotFound() throws Exception {
        Long otherOwner = createUser();
        Long otherStoreId = createStore(otherOwner);

        postAs(otherOwner, schedulesUrl(otherStoreId),
                scheduleJson(employeeMemberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM work_schedules", Integer.class)).isEqualTo(1);
    }

    @Test
    void otherStoreSchedulesAreNotListed() throws Exception {
        Long otherOwner = createUser();
        Long otherStoreId = createStore(otherOwner);

        getAs(otherOwner, schedulesUrl(otherStoreId) + WEEK)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private void assertManagerApisForbidden(Long userId) throws Exception {
        assertForbidden(getAs(userId, schedulesUrl(storeId) + WEEK));
        assertForbidden(postAs(userId, schedulesUrl(storeId),
                scheduleJson(employeeMemberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00")));
        assertForbidden(putAs(userId, schedulesUrl(storeId) + "/" + scheduleId, UPDATE_JSON));
        assertForbidden(deleteAs(userId, schedulesUrl(storeId) + "/" + scheduleId));
        assertForbidden(postAs(userId, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-01-14\"}"));
    }

    private static void assertForbidden(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
    }

    private void assertScheduleUnchanged() {
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM work_schedules", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT HOUR(start_at) FROM work_schedules WHERE id = ?",
                Integer.class, scheduleId)).isEqualTo(9);
    }
}
