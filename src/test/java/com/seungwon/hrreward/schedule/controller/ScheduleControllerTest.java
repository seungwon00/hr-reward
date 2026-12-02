package com.seungwon.hrreward.schedule.controller;

import com.seungwon.hrreward.store.StoreApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 2030-01-07은 월요일
class ScheduleControllerTest extends StoreApiTestSupport {

    private static final String WEEK = "?from=2030-01-07&to=2030-01-13";

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long employeeMemberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        employeeMemberId = addActiveEmployee(storeId, owner, employee);
    }

    @Test
    void managerCreatesAndListsWeeklySchedules() throws Exception {
        Long manager = createUser();
        Long managerMemberId = addActiveManager(storeId, owner, manager);

        postAs(manager, schedulesUrl(storeId), scheduleJson(employeeMemberId, "2030-01-07T22:00:00", "2030-01-08T06:00:00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.scheduleId").isNumber())
                .andExpect(jsonPath("$.memberId").value(employeeMemberId))
                .andExpect(jsonPath("$.memberName").isString())
                .andExpect(jsonPath("$.startAt").value("2030-01-07T22:00:00"))
                .andExpect(jsonPath("$.endAt").value("2030-01-08T06:00:00"));
        // MANAGER 본인 근무도 등록할 수 있다
        createSchedule(manager, storeId, managerMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");
        // 기간 밖 (다음 주 월요일)
        createSchedule(manager, storeId, employeeMemberId, "2030-01-14T09:00:00", "2030-01-14T18:00:00");

        getAs(manager, schedulesUrl(storeId) + WEEK)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].memberId").value(managerMemberId))
                .andExpect(jsonPath("$[1].memberId").value(employeeMemberId));
    }

    @Test
    void overnightShiftBelongsToStartDate() throws Exception {
        // 일요일 22:00 ~ 월요일 06:00 은 지난주(일요일) 근무
        createSchedule(owner, storeId, employeeMemberId, "2030-01-13T22:00:00", "2030-01-14T06:00:00");

        getAs(owner, schedulesUrl(storeId) + WEEK).andExpect(jsonPath("$.length()").value(1));
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-14&to=2030-01-20").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void employeeSeesOnlyOwnSchedules() throws Exception {
        Long otherMemberId = addActiveEmployee(storeId, owner, createUser());
        createSchedule(owner, storeId, employeeMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");
        createSchedule(owner, storeId, otherMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");

        getAs(employee, schedulesUrl(storeId) + "/me" + WEEK)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].memberId").value(employeeMemberId));
    }

    @Test
    void overlappingScheduleIsRejected() throws Exception {
        createSchedule(owner, storeId, employeeMemberId, "2030-01-07T22:00:00", "2030-01-08T06:00:00");

        // 자정을 넘긴 근무와 다음 날 새벽 근무가 겹친다
        postAs(owner, schedulesUrl(storeId), scheduleJson(employeeMemberId, "2030-01-08T05:00:00", "2030-01-08T09:00:00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("W003"));
        // 맞닿는 근무(분할 근무)는 허용
        createSchedule(owner, storeId, employeeMemberId, "2030-01-08T06:00:00", "2030-01-08T09:00:00");
        // 다른 직원은 같은 시간에 근무할 수 있다
        Long otherMemberId = addActiveEmployee(storeId, owner, createUser());
        createSchedule(owner, storeId, otherMemberId, "2030-01-07T22:00:00", "2030-01-08T06:00:00");
    }

    @Test
    void invalidRangeIsRejected() throws Exception {
        postAs(owner, schedulesUrl(storeId), scheduleJson(employeeMemberId, "2030-01-07T09:00:00", "2030-01-08T09:30:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("W002"));
        postAs(owner, schedulesUrl(storeId), "{\"memberId\":" + employeeMemberId + "}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    @Test
    void breakIsSavedAndExcludedFromWorkMinutes() throws Exception {
        postAs(owner, schedulesUrl(storeId),
                scheduleJson(employeeMemberId, "2030-01-07T10:00:00", "2030-01-07T18:00:00", 60))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.breakMinutes").value(60))
                .andExpect(jsonPath("$.workMinutes").value(420));

        getAs(employee, schedulesUrl(storeId) + "/me" + WEEK)
                .andExpect(jsonPath("$[0].breakMinutes").value(60))
                .andExpect(jsonPath("$[0].workMinutes").value(420));
    }

    @Test
    void breakBelowLegalMinimumIsAllowed() throws Exception {
        // 8시간 근무에 휴게 0분. 법정 최소 미만 경고는 화면 몫이고 저장은 허용한다
        postAs(owner, schedulesUrl(storeId),
                scheduleJson(employeeMemberId, "2030-01-07T10:00:00", "2030-01-07T18:00:00", 0))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.workMinutes").value(480));
    }

    @Test
    void invalidBreakIsRejected() throws Exception {
        postAs(owner, schedulesUrl(storeId),
                scheduleJson(employeeMemberId, "2030-01-07T10:00:00", "2030-01-07T14:00:00", 240))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("W004"));
        postAs(owner, schedulesUrl(storeId),
                scheduleJson(employeeMemberId, "2030-01-07T10:00:00", "2030-01-07T14:00:00", -10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("W004"));
        postAs(owner, schedulesUrl(storeId), "{\"memberId\":" + employeeMemberId
                + ",\"startAt\":\"2030-01-07T10:00:00\",\"endAt\":\"2030-01-07T14:00:00\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors[0].field").value("breakMinutes"));

        Long scheduleId = createSchedule(owner, storeId, employeeMemberId, "2030-01-07T10:00:00", "2030-01-07T18:00:00", 60);
        // 근무를 줄이면서 휴게가 근무 길이 이상이 되면 거절하고 기존 값 유지
        putAs(owner, schedulesUrl(storeId) + "/" + scheduleId, scheduleUpdateJson("2030-01-07T10:00:00", "2030-01-07T11:00:00", 60))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("W004"));
        assertThat(jdbcTemplate.queryForObject("SELECT break_minutes FROM work_schedules WHERE id = ?",
                Integer.class, scheduleId)).isEqualTo(60);
    }

    @Test
    void scheduleOnlyForActiveMember() throws Exception {
        Long pendingMemberId = join(createUser(), issueCode(storeId, owner));

        postAs(owner, schedulesUrl(storeId), scheduleJson(pendingMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("M001"));
    }

    @Test
    void updateChangesTimesAndChecksOverlap() throws Exception {
        Long scheduleId = createSchedule(owner, storeId, employeeMemberId, "2030-01-07T09:00:00", "2030-01-07T13:00:00");
        createSchedule(owner, storeId, employeeMemberId, "2030-01-07T18:00:00", "2030-01-07T22:00:00");

        // 자기 자신과는 겹침으로 보지 않는다
        putAs(owner, schedulesUrl(storeId) + "/" + scheduleId,
                scheduleUpdateJson("2030-01-07T10:00:00", "2030-01-07T14:00:00", 30))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startAt").value("2030-01-07T10:00:00"))
                .andExpect(jsonPath("$.endAt").value("2030-01-07T14:00:00"))
                .andExpect(jsonPath("$.breakMinutes").value(30));
        putAs(owner, schedulesUrl(storeId) + "/" + scheduleId,
                scheduleUpdateJson("2030-01-07T10:00:00", "2030-01-07T19:00:00", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("W003"));

        assertThat(jdbcTemplate.queryForObject("SELECT HOUR(end_at) FROM work_schedules WHERE id = ?",
                Integer.class, scheduleId)).isEqualTo(14);
    }

    @Test
    void deleteRemovesSchedule() throws Exception {
        Long scheduleId = createSchedule(owner, storeId, employeeMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");

        deleteAs(owner, schedulesUrl(storeId) + "/" + scheduleId).andExpect(status().isNoContent());
        deleteAs(owner, schedulesUrl(storeId) + "/" + scheduleId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("W001"));
    }

    @Test
    void periodIsValidated() throws Exception {
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-13&to=2030-01-07")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        // 최대 42일 (월간 달력 6주): 43일은 거절
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-01&to=2030-02-12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-01&to=2030-02-11").andExpect(status().isOk());
        getAs(employee, schedulesUrl(storeId) + "/me?from=2030-01-01&to=2030-02-11").andExpect(status().isOk());
        getAs(employee, schedulesUrl(storeId) + "/me?from=2030-01-01&to=2030-02-12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-07")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors[0].field").value("to"));
    }

    @Test
    void copyPreviousWeekSkipsOverlapsAndInactiveMembers() throws Exception {
        Long leaver = createUser();
        Long leaverMemberId = addActiveEmployee(storeId, owner, leaver);
        // 지난주(2029-12-31 주) 일정 3건
        createSchedule(owner, storeId, employeeMemberId, "2029-12-31T09:00:00", "2029-12-31T18:00:00");
        createSchedule(owner, storeId, employeeMemberId, "2030-01-06T22:00:00", "2030-01-07T06:00:00", 30);
        // 대상 주에 이미 있는 근무와 겹치는 것
        createSchedule(owner, storeId, employeeMemberId, "2030-01-07T12:00:00", "2030-01-07T15:00:00");
        // 퇴사한 직원의 지난 일정 (시작한 일정은 퇴사해도 남는다. 테스트 날짜가 미래라 퇴사 후 직접 넣는다)
        postAs(owner, membersUrl(storeId) + "/" + leaverMemberId + "/resign").andExpect(status().isOk());
        jdbcTemplate.update("""
                INSERT INTO work_schedules (store_id, store_member_id, start_at, end_at, break_minutes, created_at, updated_at)
                VALUES (?, ?, '2030-01-01 09:00:00', '2030-01-01 18:00:00', 60, NOW(6), NOW(6))
                """, storeId, leaverMemberId);

        postAs(owner, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-01-07\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1))
                .andExpect(jsonPath("$.skippedCount").value(2));

        getAs(owner, schedulesUrl(storeId) + WEEK)
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].startAt").value("2030-01-07T12:00:00"))
                .andExpect(jsonPath("$[1].startAt").value("2030-01-13T22:00:00"))
                .andExpect(jsonPath("$[1].endAt").value("2030-01-14T06:00:00"))
                // 휴게시간도 함께 복사된다
                .andExpect(jsonPath("$[1].breakMinutes").value(30))
                .andExpect(jsonPath("$[1].workMinutes").value(450));

        // 다시 복사하면 모두 겹쳐서 건너뛴다
        postAs(owner, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-01-07\"}")
                .andExpect(jsonPath("$.createdCount").value(0))
                .andExpect(jsonPath("$.skippedCount").value(3));
    }

    @Test
    void copyRequiresMonday() throws Exception {
        postAs(owner, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-01-08\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }
}
