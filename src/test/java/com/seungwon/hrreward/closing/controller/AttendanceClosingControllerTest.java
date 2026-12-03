package com.seungwon.hrreward.closing.controller;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 2030-01-07은 월요일. 2030년 1월을 마감한다
class AttendanceClosingControllerTest extends AttendanceApiTestSupport {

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
    }

    @Test
    void closeSnapshotsMonthlySummary() throws Exception {
        // 정상 근무: 08:55 ~ 18:00, 휴게 60 → 485분
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        now("2030-01-07T08:55:00");
        clockInOk(employee, storeId);
        now("2030-01-07T18:00:00");
        clockOut(employee, storeId).andExpect(status().isOk());

        // 지각 후 미퇴근
        createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        now("2030-01-08T09:10:00");
        clockInOk(employee, storeId);

        // 결근
        createSchedule(owner, storeId, memberId, "2030-01-09T09:00:00", "2030-01-09T18:00:00", 60);

        // 일정 외 근무 2시간 (이 출근이 1/8 기록을 미퇴근으로 닫는다)
        now("2030-01-10T10:00:00");
        clockInOk(employee, storeId);
        now("2030-01-10T12:00:00");
        clockOut(employee, storeId).andExpect(status().isOk());

        // 월말 야간 근무: 1월 귀속
        createSchedule(owner, storeId, memberId, "2030-01-31T22:00:00", "2030-02-01T06:00:00", 0);
        now("2030-01-31T21:55:00");
        clockInOk(employee, storeId);

        // 근무 중이면 미리보기에 막는 항목으로 나오고 마감할 수 없다
        now("2030-02-01T03:00:00");
        monthOf(owner, "2030-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.closable").value(false))
                .andExpect(jsonPath("$.blockers.length()").value(1))
                .andExpect(jsonPath("$.blockers[0].status").value("WORKING"))
                .andExpect(jsonPath("$.summaries[0].missingClockOutCount").value(1));
        close("2030-01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K004"));

        now("2030-02-01T06:00:00");
        clockOut(employee, storeId).andExpect(status().isOk());

        now("2030-02-01T07:00:00");
        close("2030-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.yearMonth").value("2030-01"))
                .andExpect(jsonPath("$.periodStart").value("2030-01-01"))
                .andExpect(jsonPath("$.periodEnd").value("2030-01-31"))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closing.closedAt").value("2030-02-01T07:00:00"))
                .andExpect(jsonPath("$.closing.closedByName").isString())
                .andExpect(jsonPath("$.cancelable").value(true))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.summaries.length()").value(1))
                .andExpect(jsonPath("$.summaries[0].memberId").value(memberId))
                .andExpect(jsonPath("$.summaries[0].memberStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.summaries[0].scheduleCount").value(4))
                .andExpect(jsonPath("$.summaries[0].unscheduledCount").value(1))
                // 출근한 귀속일: 1/7, 1/8, 1/10, 1/31
                .andExpect(jsonPath("$.summaries[0].workDayCount").value(4))
                // 1/7 08:55 ~ 18:00(545분 - 휴게 60) + 일정 외 120 + 야간 21:55 ~ 06:00(485분, 휴게 0)
                .andExpect(jsonPath("$.summaries[0].workMinutes").value(1090))
                .andExpect(jsonPath("$.summaries[0].lateCount").value(1))
                .andExpect(jsonPath("$.summaries[0].earlyLeaveCount").value(0))
                .andExpect(jsonPath("$.summaries[0].absentCount").value(1))
                .andExpect(jsonPath("$.summaries[0].missingClockOutCount").value(1));

        close("2030-01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K003"));
    }

    @Test
    void unstartedOvernightShiftBlocksUntilItEnds() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-31T23:00:00", "2030-02-01T05:00:00", 0);

        now("2030-02-01T04:59:00");
        close("2030-01").andExpect(jsonPath("$.code").value("K004"));
        monthOf(owner, "2030-01").andExpect(jsonPath("$.blockers[0].status").value("BEFORE_WORK"));

        now("2030-02-01T05:00:00");
        close("2030-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summaries[0].absentCount").value(1))
                .andExpect(jsonPath("$.summaries[0].workDayCount").value(0));
    }

    @Test
    void scheduleChangesInClosedMonthAreRejected() throws Exception {
        Long janSchedule = createSchedule(owner, storeId, memberId, "2030-01-09T09:00:00", "2030-01-09T18:00:00", 60);
        Long febSchedule = createSchedule(owner, storeId, memberId, "2030-02-05T09:00:00", "2030-02-05T18:00:00", 60);
        now("2030-02-01T07:00:00");
        close("2030-01").andExpect(status().isCreated());

        // 등록: 시작일 기준. 1/31 시작 야간 근무도 1월이다
        postAs(owner, schedulesUrl(storeId), scheduleJson(memberId, "2030-01-31T22:00:00", "2030-02-01T06:00:00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K001"));
        postAs(owner, schedulesUrl(storeId), scheduleJson(memberId, "2030-02-01T00:00:00", "2030-02-01T06:00:00"))
                .andExpect(status().isCreated());

        // 수정: 마감 달에서 빼내기, 마감 달로 넣기 모두 거절
        putAs(owner, schedulesUrl(storeId) + "/" + janSchedule,
                scheduleUpdateJson("2030-02-06T09:00:00", "2030-02-06T18:00:00", 60))
                .andExpect(jsonPath("$.code").value("K001"));
        putAs(owner, schedulesUrl(storeId) + "/" + febSchedule,
                scheduleUpdateJson("2030-01-20T09:00:00", "2030-01-20T18:00:00", 60))
                .andExpect(jsonPath("$.code").value("K001"));
        putAs(owner, schedulesUrl(storeId) + "/" + febSchedule,
                scheduleUpdateJson("2030-02-07T09:00:00", "2030-02-07T18:00:00", 60))
                .andExpect(status().isOk());

        deleteAs(owner, schedulesUrl(storeId) + "/" + janSchedule)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K001"));

        // 지난주 복사: 대상 주(1/28 ~ 2/3)에 마감일이 있으면 전체 거절
        postAs(owner, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-01-28\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K001"));
        postAs(owner, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-02-04\"}")
                .andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM work_schedules WHERE id = ?", Integer.class, janSchedule)).isEqualTo(1);
    }

    @Test
    void notEndedMonthCannotBeClosed() throws Exception {
        now("2030-01-31T23:59:59");
        close("2030-01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K002"));
        close("2030-03").andExpect(jsonPath("$.code").value("K002"));
        monthOf(owner, "2030-01")
                .andExpect(jsonPath("$.status").value("NOT_ENDED"))
                .andExpect(jsonPath("$.closable").value(false))
                .andExpect(jsonPath("$.closing").value(nullValue()));
    }

    @Test
    void cancelKeepsHistoryAndAllowsReclosing() throws Exception {
        now("2030-02-01T07:00:00");
        close("2029-12").andExpect(status().isCreated()).andExpect(jsonPath("$.summaries.length()").value(0));

        now("2030-02-02T09:00:00");
        postAs(owner, closingsUrl() + "/2029-12/cancel")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.closable").value(true))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].cancelledAt").value("2030-02-02T09:00:00"))
                .andExpect(jsonPath("$.history[0].cancelledByName").isString());
        postAs(owner, closingsUrl() + "/2029-12/cancel")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("K005"));

        // 취소 후에는 다시 일정을 바꿀 수 있고, 재마감하면 새 스냅샷이 생긴다
        createSchedule(owner, storeId, memberId, "2029-12-30T09:00:00", "2029-12-30T13:00:00", 0);
        close("2029-12")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.history.length()").value(2))
                // 이력은 최신순: 새 마감이 먼저, 취소된 이전 마감이 다음
                .andExpect(jsonPath("$.history[0].cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.history[1].cancelledAt").value("2030-02-02T09:00:00"))
                .andExpect(jsonPath("$.summaries.length()").value(1))
                .andExpect(jsonPath("$.summaries[0].absentCount").value(1));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_closings WHERE store_id = ?", Integer.class, storeId)).isEqualTo(2);
    }

    @Test
    void snapshotKeepsMemberStatusAtClosing() throws Exception {
        Long leaver = createUser();
        Long leaverId = addActiveEmployee(storeId, owner, leaver);
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        createSchedule(owner, storeId, leaverId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        // 퇴사 시 시작 전 일정은 지워지므로 근무가 끝난 뒤 퇴사
        now("2030-01-20T09:00:00");
        postAs(owner, membersUrl(storeId) + "/" + leaverId + "/resign").andExpect(status().isOk());

        now("2030-02-01T07:00:00");
        close("2030-01")
                .andExpect(jsonPath("$.summaries.length()").value(2))
                .andExpect(jsonPath("$.summaries[0].memberStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.summaries[1].memberId").value(leaverId))
                .andExpect(jsonPath("$.summaries[1].memberStatus").value("LEFT"));

        // 마감 후 퇴사해도 스냅샷의 상태는 그대로다
        postAs(owner, membersUrl(storeId) + "/" + memberId + "/resign").andExpect(status().isOk());
        monthOf(owner, "2030-01").andExpect(jsonPath("$.summaries[0].memberStatus").value("ACTIVE"));
    }

    @Test
    void closedPeriodsAreListedForEmployees() throws Exception {
        now("2030-03-01T07:00:00");
        close("2030-01").andExpect(status().isCreated());
        close("2030-02").andExpect(status().isCreated());
        postAs(owner, closingsUrl() + "/2030-02/cancel").andExpect(status().isOk());
        close("2029-12").andExpect(status().isCreated());

        getAs(employee, closingsUrl() + "?year=2030")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].yearMonth").value("2030-01"))
                .andExpect(jsonPath("$[0].periodEnd").value("2030-01-31"))
                .andExpect(jsonPath("$[0].closedAt").value("2030-03-01T07:00:00"));
    }

    @Test
    void onlyOwnerClosesAndCancels() throws Exception {
        Long manager = createUser();
        addActiveManager(storeId, owner, manager);
        Long outsider = createUser();
        createStore(outsider);
        now("2030-02-01T07:00:00");

        postAs(manager, closingsUrl(), "{\"yearMonth\":\"2030-01\"}").andExpect(status().isForbidden());
        postAs(employee, closingsUrl(), "{\"yearMonth\":\"2030-01\"}").andExpect(status().isForbidden());
        postAs(outsider, closingsUrl(), "{\"yearMonth\":\"2030-01\"}").andExpect(status().isForbidden());
        close("2030-01").andExpect(status().isCreated());

        postAs(manager, closingsUrl() + "/2030-01/cancel").andExpect(status().isForbidden());
        // 미리보기·이력은 MANAGER까지, 직원과 다른 매장은 불가
        monthOf(manager, "2030-01").andExpect(status().isOk());
        monthOf(employee, "2030-01").andExpect(status().isForbidden());
        monthOf(outsider, "2030-01").andExpect(status().isForbidden());
        getAs(outsider, closingsUrl() + "?year=2030").andExpect(status().isForbidden());
    }

    @Test
    void invalidMonthIsRejected() throws Exception {
        postAs(owner, closingsUrl(), "{}").andExpect(status().isBadRequest());
        postAs(owner, closingsUrl(), "{\"yearMonth\":\"2030-13\"}").andExpect(status().isBadRequest());
        monthOf(owner, "2030-1x").andExpect(status().isBadRequest());
    }

    private ResultActions close(String yearMonth) throws Exception {
        return postAs(owner, closingsUrl(), "{\"yearMonth\":\"" + yearMonth + "\"}");
    }

    private ResultActions monthOf(Long userId, String yearMonth) throws Exception {
        return getAs(userId, closingsUrl() + "/" + yearMonth);
    }

    private String closingsUrl() {
        return "/api/v1/stores/" + storeId + "/attendance-closings";
    }
}
