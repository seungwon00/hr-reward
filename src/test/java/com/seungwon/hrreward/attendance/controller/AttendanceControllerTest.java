package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 2030-01-07은 월요일. 시계를 옮겨 가며 출퇴근과 상태 판정을 검증한다
class AttendanceControllerTest extends AttendanceApiTestSupport {

    private static final String DAY = "?from=2030-01-07&to=2030-01-07";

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

    private Long daySchedule() throws Exception {
        return createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
    }

    @Test
    void clockInLinksScheduleAndClockOutCompletes() throws Exception {
        Long scheduleId = daySchedule();

        now("2030-01-07T08:58:30");
        clockIn(employee, storeId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduleId").value(scheduleId))
                .andExpect(jsonPath("$.attendanceId").isNumber())
                .andExpect(jsonPath("$.memberId").value(memberId))
                .andExpect(jsonPath("$.clockInAt").value("2030-01-07T08:58:30"))
                .andExpect(jsonPath("$.status").value("WORKING"))
                .andExpect(jsonPath("$.late").value(false))
                .andExpect(jsonPath("$.unscheduled").value(false));

        now("2030-01-07T18:01:00");
        clockOut(employee, storeId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.clockOutAt").value("2030-01-07T18:01:00"))
                .andExpect(jsonPath("$.earlyLeave").value(false))
                // 체류 08:58 ~ 18:01 = 543분, 일정 휴게 60분 차감
                .andExpect(jsonPath("$.workMinutes").value(483));
    }

    @Test
    void clockInBeforeWindowIsUnscheduled() throws Exception {
        daySchedule();

        // 시작 60분 전(08:00)보다 이르면 일정에 연결하지 않는다
        now("2030-01-07T07:59:00");
        clockIn(employee, storeId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduleId").value(nullValue()))
                .andExpect(jsonPath("$.unscheduled").value(true));

        getAs(owner, attendancesUrl(storeId) + "/today")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].unscheduled").value(true))
                .andExpect(jsonPath("$[0].status").value("WORKING"))
                .andExpect(jsonPath("$[1].scheduleId").isNumber())
                .andExpect(jsonPath("$[1].status").value("BEFORE_WORK"));
    }

    @Test
    void graceAtClockInIsKeptAfterSettingChanges() throws Exception {
        // 월요일: 허용 5분일 때 09:05 출근, 17:55 퇴근 → 정상
        daySchedule();
        now("2030-01-07T09:05:59");
        clockIn(employee, storeId).andExpect(jsonPath("$.late").value(false));
        now("2030-01-07T17:55:00");
        clockOut(employee, storeId).andExpect(jsonPath("$.earlyLeave").value(false));

        // 허용 시간을 0분으로 변경
        patchAs(owner, "/api/v1/stores/" + storeId + "/attendance-settings",
                "{\"lateGraceMinutes\":0,\"earlyLeaveGraceMinutes\":0}").andExpect(status().isOk());

        // 화요일: 같은 시각이지만 변경 후 출근이라 지각·조퇴
        createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        now("2030-01-08T09:05:59");
        clockIn(employee, storeId).andExpect(jsonPath("$.late").value(true));
        now("2030-01-08T17:55:00");
        clockOut(employee, storeId).andExpect(jsonPath("$.earlyLeave").value(true));

        // 각 기록은 출근 시점의 허용 시간으로 판정이 유지된다
        getAs(owner, attendancesUrl(storeId) + "?from=2030-01-07&to=2030-01-08")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].late").value(false))
                .andExpect(jsonPath("$[0].earlyLeave").value(false))
                .andExpect(jsonPath("$[1].late").value(true))
                .andExpect(jsonPath("$[1].earlyLeave").value(true));

        // 다시 늘려도 화요일 기록은 그대로 지각·조퇴
        patchAs(owner, "/api/v1/stores/" + storeId + "/attendance-settings",
                "{\"lateGraceMinutes\":30,\"earlyLeaveGraceMinutes\":30}").andExpect(status().isOk());
        getAs(owner, attendancesUrl(storeId) + "?from=2030-01-07&to=2030-01-08")
                .andExpect(jsonPath("$[0].late").value(false))
                .andExpect(jsonPath("$[1].late").value(true))
                .andExpect(jsonPath("$[1].earlyLeave").value(true));
    }

    @Test
    void doubleClockInAndClockOutWithoutClockIn() throws Exception {
        now("2030-01-07T09:00:00");
        clockOut(employee, storeId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("T002"));
        clockInOk(employee, storeId);
        clockIn(employee, storeId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("T001"));
    }

    @Test
    void expiredRecordBecomesMissingClockOutAndNextClockInClosesIt() throws Exception {
        daySchedule();
        now("2030-01-07T09:00:00");
        Long firstId = clockInOk(employee, storeId);

        // 종료(18:00) + 6시간이 지나면 퇴근할 수 없다
        now("2030-01-08T00:00:01");
        clockOut(employee, storeId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("T003"));
        getAs(owner, attendancesUrl(storeId) + DAY)
                .andExpect(jsonPath("$[0].status").value("MISSING_CLOCK_OUT"));

        // 다음 출근 때 미퇴근으로 닫고 새 기록을 만든다. 원본 퇴근 시각은 비워 둔다
        now("2030-01-08T09:00:00");
        clockInOk(employee, storeId);
        assertThat(jdbcTemplate.queryForMap(
                "SELECT clock_out_at, missed_clock_out_at FROM attendance_records WHERE id = ?", firstId))
                .containsEntry("clock_out_at", null)
                .extractingByKey("missed_clock_out_at").isNotNull();
        getAs(owner, attendancesUrl(storeId) + DAY)
                .andExpect(jsonPath("$[0].status").value("MISSING_CLOCK_OUT"));
    }

    @Test
    void splitShiftsLinkInOrder() throws Exception {
        Long morning = createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T13:00:00", 0);
        Long afternoon = createSchedule(owner, storeId, memberId, "2030-01-07T14:00:00", "2030-01-07T18:00:00", 0);

        now("2030-01-07T08:30:00");
        clockIn(employee, storeId).andExpect(jsonPath("$.scheduleId").value(morning));
        now("2030-01-07T13:00:00");
        clockOutOk();
        // 13:30은 두 일정 모두 후보지만 오전 일정은 이미 연결돼 있어 오후 일정에 연결된다
        now("2030-01-07T13:30:00");
        clockIn(employee, storeId).andExpect(jsonPath("$.scheduleId").value(afternoon));
    }

    @Test
    void absentAfterScheduleEnds() throws Exception {
        daySchedule();

        now("2030-01-07T17:59:00");
        getAs(owner, attendancesUrl(storeId) + DAY).andExpect(jsonPath("$[0].status").value("BEFORE_WORK"));
        now("2030-01-07T18:00:00");
        getAs(owner, attendancesUrl(storeId) + DAY)
                .andExpect(jsonPath("$[0].status").value("ABSENT"))
                .andExpect(jsonPath("$[0].attendanceId").value(nullValue()))
                .andExpect(jsonPath("$[0].breakMinutes").value(60));
    }

    @Test
    void overnightWorkStaysInTodayWhileOpen() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T22:00:00", "2030-01-08T06:00:00", 30);
        now("2030-01-07T21:55:00");
        clockInOk(employee, storeId);

        // 다음 날 새벽: 근무는 월요일 소속이지만 열린 기록이라 오늘 화면에도 보인다
        now("2030-01-08T02:00:00");
        getAs(employee, attendancesUrl(storeId) + "/me/today")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("WORKING"));
        getAs(owner, attendancesUrl(storeId) + "/today")
                .andExpect(jsonPath("$.length()").value(1));

        now("2030-01-08T06:00:00");
        clockOut(employee, storeId)
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.workMinutes").value(455));
    }

    @Test
    void employeeSeesOnlyOwnRecords() throws Exception {
        Long other = createUser();
        Long otherMemberId = addActiveEmployee(storeId, owner, other);
        daySchedule();
        createSchedule(owner, storeId, otherMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        now("2030-01-07T09:00:00");
        clockInOk(other, storeId);

        getAs(employee, attendancesUrl(storeId) + "/me" + DAY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].memberId").value(memberId))
                .andExpect(jsonPath("$[0].status").value("BEFORE_WORK"));

        getAs(owner, attendancesUrl(storeId) + DAY + "&memberId=" + otherMemberId)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].memberId").value(otherMemberId))
                .andExpect(jsonPath("$[0].status").value("WORKING"));
        getAs(owner, attendancesUrl(storeId) + DAY).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void periodIsValidated() throws Exception {
        // 최대 42일 (월간 달력 6주): 43일은 거절
        getAs(owner, attendancesUrl(storeId) + "?from=2030-01-01&to=2030-02-12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        getAs(owner, attendancesUrl(storeId) + "?from=2030-01-01&to=2030-02-11").andExpect(status().isOk());
        getAs(employee, attendancesUrl(storeId) + "/me?from=2030-01-01&to=2030-02-11").andExpect(status().isOk());
        getAs(employee, attendancesUrl(storeId) + "/me?from=2030-01-01&to=2030-02-12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        getAs(employee, attendancesUrl(storeId) + "/me?from=2030-01-07")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    private void clockOutOk() throws Exception {
        clockOut(employee, storeId).andExpect(status().isOk());
    }
}
