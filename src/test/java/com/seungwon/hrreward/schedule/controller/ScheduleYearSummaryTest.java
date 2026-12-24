package com.seungwon.hrreward.schedule.controller;

import com.seungwon.hrreward.global.config.ClockConfig;
import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ScheduleYearSummaryTest extends StoreApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long alice;
    private Long aliceMemberId;
    private Long bob;
    private Long bobMemberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        alice = createUser();
        aliceMemberId = addActiveEmployee(storeId, owner, alice);
        bob = createUser();
        bobMemberId = addActiveEmployee(storeId, owner, bob);

        createSchedule(owner, storeId, aliceMemberId, "2030-03-04T09:00:00", "2030-03-04T18:00:00", 60);
        createSchedule(owner, storeId, bobMemberId, "2030-03-04T10:00:00", "2030-03-04T15:00:00");
        // 야간 근무: 시작한 3/5에만 센다 (3/6에는 없음)
        createSchedule(owner, storeId, aliceMemberId, "2030-03-05T22:00:00", "2030-03-06T06:00:00");
        // 해를 넘는 야간 근무는 시작한 2029년 몫, 다음 해 근무도 빠진다
        createSchedule(owner, storeId, bobMemberId, "2029-12-31T22:00:00", "2030-01-01T06:00:00");
        createSchedule(owner, storeId, bobMemberId, "2031-01-01T09:00:00", "2031-01-01T10:00:00");
    }

    @Test
    void sumsShiftsMembersAndMinutesByStartDate() throws Exception {
        getAs(owner, summaryUrl() + "?year=2030")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2030))
                .andExpect(jsonPath("$.storeFirstYear").value(LocalDate.now(ClockConfig.ZONE).getYear()))
                .andExpect(jsonPath("$.days", hasSize(2)))
                .andExpect(jsonPath("$.days[0].date").value("2030-03-04"))
                .andExpect(jsonPath("$.days[0].shiftCount").value(2))
                .andExpect(jsonPath("$.days[0].memberCount").value(2))
                .andExpect(jsonPath("$.days[0].minutes").value(480 + 300))
                .andExpect(jsonPath("$.days[1].date").value("2030-03-05"))
                .andExpect(jsonPath("$.days[1].shiftCount").value(1))
                .andExpect(jsonPath("$.days[1].minutes").value(480))
                .andExpect(jsonPath("$.closedMonths", hasSize(0)));

        getAs(owner, summaryUrl() + "?year=2029")
                .andExpect(jsonPath("$.days", hasSize(1)))
                .andExpect(jsonPath("$.days[0].date").value("2029-12-31"));
    }

    @Test
    void managerCanFilterByMember() throws Exception {
        Long manager = createUser();
        addActiveManager(storeId, owner, manager);

        getAs(manager, summaryUrl() + "?year=2030&memberId=" + bobMemberId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(1)))
                .andExpect(jsonPath("$.days[0].date").value("2030-03-04"))
                .andExpect(jsonPath("$.days[0].memberCount").value(1))
                .andExpect(jsonPath("$.days[0].minutes").value(300));
    }

    @Test
    void employeeSeesOnlyOwnShifts() throws Exception {
        // memberId를 비우면 본인
        getAs(alice, summaryUrl() + "?year=2030")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(2)))
                .andExpect(jsonPath("$.days[0].shiftCount").value(1))
                .andExpect(jsonPath("$.days[0].minutes").value(480));
        getAs(alice, summaryUrl() + "?year=2030&memberId=" + aliceMemberId).andExpect(status().isOk());
        getAs(alice, summaryUrl() + "?year=2030&memberId=" + bobMemberId)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
    }

    @Test
    void myEndpointReturnsOnlyOwnShiftsEvenForOwner() throws Exception {
        Long manager = createUser();
        Long managerMemberId = addActiveManager(storeId, owner, manager);
        createSchedule(owner, storeId, managerMemberId, "2030-05-01T09:00:00", "2030-05-01T12:00:00");

        getAs(manager, summaryUrl() + "/me?year=2030")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(1)))
                .andExpect(jsonPath("$.days[0].date").value("2030-05-01"))
                .andExpect(jsonPath("$.days[0].minutes").value(180));
        getAs(owner, summaryUrl() + "/me?year=2030").andExpect(jsonPath("$.days", hasSize(0)));
    }

    @Test
    void outsiderIsForbiddenAndOtherStoreMemberIsNotFound() throws Exception {
        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);
        Long otherMember = addActiveEmployee(otherStore, otherOwner, createUser());

        getAs(otherOwner, summaryUrl() + "?year=2030").andExpect(status().isForbidden());
        getAs(owner, summaryUrl() + "?year=2030&memberId=" + otherMember)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));
    }

    @Test
    void listsMonthsWithActiveClosings() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO attendance_closings (store_id, period_start, period_end, closed_by, closed_at,
                                                 created_at, updated_at)
                VALUES (?, '2030-02-01', '2030-02-28', ?, NOW(6), NOW(6), NOW(6)),
                       (?, '2030-01-01', '2030-01-31', ?, NOW(6), NOW(6), NOW(6))""", storeId, owner, storeId, owner);
        // 취소된 마감은 빠진다
        jdbcTemplate.update("""
                INSERT INTO attendance_closings (store_id, period_start, period_end, closed_by, closed_at,
                                                 cancelled_by, cancelled_at, created_at, updated_at)
                VALUES (?, '2030-03-01', '2030-03-31', ?, NOW(6), ?, NOW(6), NOW(6), NOW(6))""", storeId, owner, owner);

        getAs(alice, summaryUrl() + "?year=2030")
                .andExpect(jsonPath("$.closedMonths", contains(1, 2)));
    }

    @Test
    void rejectsYearOutOfRange() throws Exception {
        getAs(owner, summaryUrl() + "?year=2101")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    private String summaryUrl() {
        return schedulesUrl(storeId) + "/year-summary";
    }
}
