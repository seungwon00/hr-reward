package com.seungwon.hrreward.schedule.service;

import com.seungwon.hrreward.global.config.ClockConfig;
import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 퇴사(LEFT) 시 StoreMemberLeftEvent로 아직 시작하지 않은 일정만 삭제된다. 시작했거나 지난 일정은 기록이라 남는다
class ScheduleMemberLeftTest extends StoreApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long employeeMemberId;
    private Long pastId;
    private Long inProgressId;
    private Long upcomingId;
    private Long otherMemberUpcomingId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        employeeMemberId = addActiveEmployee(storeId, owner, employee);
        Long otherMemberId = addActiveEmployee(storeId, owner, createUser());

        LocalDateTime now = LocalDateTime.now(ClockConfig.ZONE).truncatedTo(ChronoUnit.MINUTES);
        pastId = schedule(employeeMemberId, now.minusDays(2), now.minusDays(2).plusHours(8));
        inProgressId = schedule(employeeMemberId, now.minusHours(1), now.plusHours(2));
        upcomingId = schedule(employeeMemberId, now.plusDays(1), now.plusDays(1).plusHours(8));
        otherMemberUpcomingId = schedule(otherMemberId, now.plusDays(1), now.plusDays(1).plusHours(8));
    }

    @Test
    void resignDeletesOnlyNotStartedSchedules() throws Exception {
        postAs(owner, membersUrl(storeId) + "/" + employeeMemberId + "/resign").andExpect(status().isOk());

        assertThat(remainingScheduleIds()).containsExactlyInAnyOrder(pastId, inProgressId, otherMemberUpcomingId);
    }

    @Test
    void leaveDeletesOnlyNotStartedSchedules() throws Exception {
        postAs(employee, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isNoContent());

        assertThat(remainingScheduleIds()).containsExactlyInAnyOrder(pastId, inProgressId, otherMemberUpcomingId);
    }

    @Test
    void failedResignKeepsSchedules() throws Exception {
        // EMPLOYEE는 다른 직원을 퇴사 처리할 수 없다 (403) → 일정도 그대로
        Long otherEmployee = createUser();
        addActiveEmployee(storeId, owner, otherEmployee);

        postAs(otherEmployee, membersUrl(storeId) + "/" + employeeMemberId + "/resign").andExpect(status().isForbidden());

        assertThat(remainingScheduleIds()).contains(upcomingId);
    }

    private Long schedule(Long memberId, LocalDateTime startAt, LocalDateTime endAt) throws Exception {
        return createSchedule(owner, storeId, memberId, startAt.toString(), endAt.toString());
    }

    private List<Long> remainingScheduleIds() {
        return jdbcTemplate.queryForList("SELECT id FROM work_schedules", Long.class);
    }
}
