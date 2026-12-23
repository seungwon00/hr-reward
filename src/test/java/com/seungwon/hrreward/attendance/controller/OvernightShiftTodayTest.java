package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 자정을 넘긴 야간 근무(2030-01-07 23:48 ~ 01-08 04:48)가 0시 이후 "오늘"에 남는지.
// 일정의 소속 날짜(근무 기록)는 시작일 그대로라 두 날에 중복으로 집계되지 않는다
class OvernightShiftTodayTest extends AttendanceApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long memberId;
    private Long overnightId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        memberId = addActiveEmployee(storeId, owner, employee);
        overnightId = createSchedule(owner, storeId, memberId, "2030-01-07T23:48:00", "2030-01-08T04:48:00", 0);
    }

    private String myToday() {
        return attendancesUrl(storeId) + "/me/today";
    }

    private String storeToday() {
        return attendancesUrl(storeId) + "/today";
    }

    private String records(String date) {
        return attendancesUrl(storeId) + "?from=" + date + "&to=" + date;
    }

    @Test
    void runningShiftFromYesterdayIsInTodayAfterMidnight() throws Exception {
        // 오늘 시작하는 낮 근무도 함께 있으면 시작 시각 순(어제 야간 → 오늘 낮)
        Long dayId = createSchedule(owner, storeId, memberId, "2030-01-08T13:00:00", "2030-01-08T18:00:00", 0);

        now("2030-01-08T00:10:00");
        getAs(employee, myToday())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].scheduleId").value(overnightId))
                .andExpect(jsonPath("$[0].scheduledStartAt").value("2030-01-07T23:48:00"))
                .andExpect(jsonPath("$[0].status").value("BEFORE_WORK"))
                .andExpect(jsonPath("$[1].scheduleId").value(dayId));
        getAs(owner, storeToday())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].scheduleId").value(overnightId))
                .andExpect(jsonPath("$[0].status").value("BEFORE_WORK"));
    }

    @Test
    void endedShiftFromYesterdayLeavesTodayAndIsCountedOnlyOnItsStartDate() throws Exception {
        now("2030-01-08T04:48:00");
        getAs(employee, myToday()).andExpect(jsonPath("$.length()").value(0));
        getAs(owner, storeToday()).andExpect(jsonPath("$.length()").value(0));

        // 근무 기록: 시작일(01-07)에만 한 건, 01-08에는 없다
        getAs(owner, records("2030-01-07"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].scheduleId").value(overnightId))
                .andExpect(jsonPath("$[0].status").value("ABSENT"));
        getAs(owner, records("2030-01-08")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void beforeMidnightTheShiftIsTodaysAndNotDuplicatedAfterMidnight() throws Exception {
        now("2030-01-07T23:50:00");
        getAs(owner, storeToday()).andExpect(jsonPath("$.length()").value(1));

        // 23:50 출근 → 0시 이후에도 열린 기록과 일정이 한 항목으로 나온다
        clockInOk(employee, storeId);
        now("2030-01-08T00:10:00");
        getAs(owner, storeToday())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].scheduleId").value(overnightId))
                .andExpect(jsonPath("$[0].status").value("WORKING"));
        getAs(employee, myToday()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void clockInAfterMidnightLinksYesterdaysShiftAndIsLate() throws Exception {
        now("2030-01-08T00:10:00");
        clockIn(employee, storeId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduleId").value(overnightId))
                .andExpect(jsonPath("$.unscheduled").value(false))
                .andExpect(jsonPath("$.status").value("WORKING"))
                // 23:48 시작에 00:10 출근: 22분 지각
                .andExpect(jsonPath("$.late").value(true));

        getAs(owner, storeToday())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].scheduleId").value(overnightId))
                .andExpect(jsonPath("$[0].late").value(true));

        // 퇴근하면 근무 기록은 시작일(01-07) 쪽에 한 건
        now("2030-01-08T04:50:00");
        clockOut(employee, storeId).andExpect(jsonPath("$.status").value("COMPLETED"));
        getAs(owner, storeToday()).andExpect(jsonPath("$.length()").value(0));
        getAs(owner, records("2030-01-07"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
        getAs(owner, records("2030-01-08")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void onTimeClockInBeforeMidnightIsNotLate() throws Exception {
        now("2030-01-07T23:45:00");
        clockIn(employee, storeId)
                .andExpect(jsonPath("$.scheduleId").value(overnightId))
                .andExpect(jsonPath("$.late").value(false))
                .andExpect(jsonPath("$.clockOutAt").value(nullValue()));
    }
}
