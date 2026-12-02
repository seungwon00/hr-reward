package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 출근이 연결된 일정: 수정·삭제 금지(409 W005), 퇴사 시 삭제 대상에서 제외
class ScheduleAttendanceLinkTest extends AttendanceApiTestSupport {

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
    void linkedScheduleCannotBeUpdatedOrDeleted() throws Exception {
        Long linked = createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long unlinked = createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        now("2030-01-07T09:00:00");
        clockInOk(employee, storeId);

        putAs(owner, schedulesUrl(storeId) + "/" + linked,
                scheduleUpdateJson("2030-01-07T10:00:00", "2030-01-07T18:00:00", 60))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("W005"));
        deleteAs(owner, schedulesUrl(storeId) + "/" + linked)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("W005"));
        assertThat(jdbcTemplate.queryForObject("SELECT HOUR(start_at) FROM work_schedules WHERE id = ?",
                Integer.class, linked)).isEqualTo(9);

        // 연결되지 않은 일정은 그대로 수정·삭제할 수 있다
        putAs(owner, schedulesUrl(storeId) + "/" + unlinked,
                scheduleUpdateJson("2030-01-08T10:00:00", "2030-01-08T18:00:00", 60)).andExpect(status().isOk());
        deleteAs(owner, schedulesUrl(storeId) + "/" + unlinked).andExpect(status().isNoContent());
    }

    @Test
    void leaveKeepsNotStartedScheduleWithAttendance() throws Exception {
        // 시작 30분 전에 출근해서 연결된 일정은 아직 시작 전이지만 기록이라 남는다
        Long linked = createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long upcoming = createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        now("2030-01-07T08:30:00");
        clockInOk(employee, storeId);

        postAs(employee, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isNoContent());

        List<Long> remaining = jdbcTemplate.queryForList("SELECT id FROM work_schedules", Long.class);
        assertThat(remaining).containsExactly(linked);
        assertThat(upcoming).isNotIn(remaining);
    }
}
