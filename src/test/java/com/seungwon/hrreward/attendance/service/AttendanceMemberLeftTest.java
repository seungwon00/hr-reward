package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 출근 중 퇴사하면 열린 기록을 퇴사 시각으로 미퇴근 처리하고, 재가입 후 다시 출근할 수 있다
class AttendanceMemberLeftTest extends AttendanceApiTestSupport {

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
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
    }

    @Test
    void leaveWhileWorkingClosesOpenRecordAndRejoinCanClockIn() throws Exception {
        now("2030-01-07T09:00:00");
        Long firstId = clockInOk(employee, storeId);

        now("2030-01-07T11:30:00");
        postAs(employee, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isNoContent());
        assertClosedAsMissed(firstId, "2030-01-07T11:30:00");

        // 재가입(같은 직원 행 재사용) → 승인 → 같은 날 다시 출근
        Long rejoinedId = join(employee, issueCode(storeId, owner));
        assertThat(rejoinedId).isEqualTo(memberId);
        postAs(owner, membersUrl(storeId) + "/" + memberId + "/approve").andExpect(status().isOk());

        now("2030-01-07T13:00:00");
        // 오전 일정은 이미 연결돼 있어 일정 외 근무로 기록된다
        clockIn(employee, storeId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.unscheduled").value(true))
                .andExpect(jsonPath("$.status").value("WORKING"));

        getAs(owner, attendancesUrl(storeId) + "?from=2030-01-07&to=2030-01-07")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].attendanceId").value(firstId))
                .andExpect(jsonPath("$[0].status").value("MISSING_CLOCK_OUT"))
                .andExpect(jsonPath("$[1].status").value("WORKING"));
    }

    @Test
    void resignByManagerAlsoClosesOpenRecord() throws Exception {
        now("2030-01-07T09:00:00");
        Long recordId = clockInOk(employee, storeId);

        now("2030-01-07T10:00:00");
        postAs(owner, membersUrl(storeId) + "/" + memberId + "/resign").andExpect(status().isOk());

        assertClosedAsMissed(recordId, "2030-01-07T10:00:00");
    }

    @Test
    void leaveWithoutOpenRecordChangesNothing() throws Exception {
        now("2030-01-07T09:00:00");
        Long recordId = clockInOk(employee, storeId);
        now("2030-01-07T18:00:00");
        clockOut(employee, storeId).andExpect(status().isOk());

        now("2030-01-07T19:00:00");
        postAs(employee, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isNoContent());

        assertThat(column(recordId, "missed_clock_out_at")).isNull();
        assertThat(column(recordId, "clock_out_at")).isEqualTo(LocalDateTime.parse("2030-01-07T18:00:00"));
    }

    // 원본 퇴근 시각은 비워 두고 퇴사 시각을 미퇴근 처리 시각으로 남긴다
    private void assertClosedAsMissed(Long recordId, String leftAt) {
        assertThat(column(recordId, "clock_out_at")).isNull();
        assertThat(column(recordId, "missed_clock_out_at")).isEqualTo(LocalDateTime.parse(leftAt));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT open_member_id FROM attendance_records WHERE id = ?", Long.class, recordId)).isNull();
    }

    private LocalDateTime column(Long recordId, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM attendance_records WHERE id = ?", LocalDateTime.class, recordId);
    }
}
