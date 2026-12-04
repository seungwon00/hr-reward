package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.CorrectionApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 2030-01-07은 월요일. 근무를 찍은 뒤 1/10 12:00에 고친다
class AttendanceCorrectionTest extends CorrectionApiTestSupport {

    private static final String LATER = "2030-01-10T12:00:00";

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long memberId;
    private Long manager;
    private Long managerMemberId;
    private Long other;
    private Long otherMemberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        memberId = addActiveEmployee(storeId, owner, employee);
        manager = createUser();
        managerMemberId = addActiveManager(storeId, owner, manager);
        other = createUser();
        otherMemberId = addActiveEmployee(storeId, owner, other);
    }

    @Test
    void employeeFillsForgottenClockOutAndOriginalIsKept() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long record = punch(employee, storeId, "2030-01-07T08:55:00", null);
        now(LATER);

        correct(employee, storeId, record, "2030-01-07T08:55:00", "2030-01-07T18:00:00", "FORGOT_CLOCK_OUT")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("APPLIED"))
                .andExpect(jsonPath("$.pendingReason").value(nullValue()))
                .andExpect(jsonPath("$.item.status").value("COMPLETED"))
                .andExpect(jsonPath("$.item.workMinutes").value(485))
                .andExpect(jsonPath("$.item.corrected").value(true))
                .andExpect(jsonPath("$.item.managerReviewed").value(false))
                .andExpect(jsonPath("$.item.clockOutAt").value("2030-01-07T18:00:00"))
                .andExpect(jsonPath("$.item.originalClockInAt").value("2030-01-07T08:55:00"))
                .andExpect(jsonPath("$.item.originalClockOutAt").value(nullValue()));

        // 원본 시각은 DB에서도 그대로다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT clock_out_at IS NULL FROM attendance_records WHERE id = ?", Boolean.class, record)).isTrue();
        history(employee, storeId, record)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalClockOutAt").value(nullValue()))
                .andExpect(jsonPath("$.clockOutAt").value("2030-01-07T18:00:00"))
                .andExpect(jsonPath("$.histories.length()").value(1))
                .andExpect(jsonPath("$.histories[0].action").value("EDITED"))
                .andExpect(jsonPath("$.histories[0].actorRole").value("EMPLOYEE"))
                .andExpect(jsonPath("$.histories[0].correctionMode").value("IMMEDIATE"))
                .andExpect(jsonPath("$.histories[0].reasonCode").value("FORGOT_CLOCK_OUT"))
                .andExpect(jsonPath("$.histories[0].beforeClockOutAt").value(nullValue()))
                .andExpect(jsonPath("$.histories[0].afterClockOutAt").value("2030-01-07T18:00:00"));
    }

    @Test
    void employeeAddsForgottenRecordToScheduleOrAsUnscheduledWork() throws Exception {
        Long schedule = createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        now(LATER);

        add(employee, storeId, null, schedule, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.result").value("APPLIED"))
                .andExpect(jsonPath("$.item.scheduleId").value(schedule))
                .andExpect(jsonPath("$.item.attendanceId").value(notNullValue()))
                .andExpect(jsonPath("$.item.source").value("MANUAL"))
                .andExpect(jsonPath("$.item.status").value("COMPLETED"))
                .andExpect(jsonPath("$.item.late").value(false))
                .andExpect(jsonPath("$.item.originalClockInAt").value(nullValue()))
                .andExpect(jsonPath("$.item.corrected").value(true));
        // 근무표가 없는 날도 일정 외 근무로 추가할 수 있다 (4시간 → 법정 휴게 30분 차감)
        add(employee, storeId, null, null, "2030-01-09T10:00:00", "2030-01-09T14:00:00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.item.unscheduled").value(true))
                .andExpect(jsonPath("$.item.workMinutes").value(210));
        // 이미 기록이 있는 일정에는 추가할 수 없다
        add(employee, storeId, null, schedule, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("T015"));
    }

    @Test
    void correctionRecalculatesLateAndRewardProgress() throws Exception {
        now("2030-01-02T10:00:00");
        Long templateId = longAt(postAs(owner, "/api/v1/stores/" + storeId + "/coupon-templates",
                "{\"name\":\"음료 1잔 무료\",\"validDays\":7}"), "$.templateId");
        postAs(owner, "/api/v1/stores/" + storeId + "/reward-rules",
                "{\"type\":\"PERFECT_ATTENDANCE\",\"name\":\"개근 보상\",\"minScheduleCount\":1,"
                        + "\"couponTemplateId\":" + templateId + ",\"quantity\":1}")
                .andExpect(status().isCreated());
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long record = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        now(LATER);
        String progressUrl = "/api/v1/stores/" + storeId + "/rewards/me/progress";
        getAs(employee, progressUrl)
                .andExpect(jsonPath("$[0].status").value("MISSED"))
                .andExpect(jsonPath("$[0].failureKind").value("LATE"));

        correct(employee, storeId, record, "2030-01-07T09:00:00", "2030-01-07T18:00:00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.item.late").value(false))
                .andExpect(jsonPath("$.item.workMinutes").value(480));

        getAs(employee, progressUrl)
                .andExpect(jsonPath("$[0].status").value(not("MISSED")))
                .andExpect(jsonPath("$[0].failureKind").value(nullValue()));
    }

    @Test
    void approvalModeKeepsRecordUntilApproved() throws Exception {
        setCorrectionMode(owner, storeId, "APPROVAL");
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long record = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        now(LATER);

        ResultActions requested = correct(employee, storeId, record, "2030-01-07T09:00:00", "2030-01-07T18:00:00",
                "WRONG_TIME")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("PENDING"))
                .andExpect(jsonPath("$.pendingReason").value("APPROVAL_MODE"))
                .andExpect(jsonPath("$.item.clockInAt").value("2030-01-07T09:10:00"))
                .andExpect(jsonPath("$.item.late").value(true))
                .andExpect(jsonPath("$.item.pendingRequest.clockInAt").value("2030-01-07T09:00:00"))
                .andExpect(jsonPath("$.request.status").value("PENDING"));
        Long requestId = requestIdOf(requested);

        getAs(owner, attendancesUrl(storeId) + "?from=2030-01-07&to=2030-01-07")
                .andExpect(jsonPath("$[0].pendingRequest.requestId").value(requestId))
                .andExpect(jsonPath("$[0].pendingRequest.pendingReason").value("APPROVAL_MODE"));
        pending(manager, storeId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.requests[0].originalClockInAt").value("2030-01-07T09:10:00"))
                .andExpect(jsonPath("$.requests[0].requestedClockInAt").value("2030-01-07T09:00:00"))
                .andExpect(jsonPath("$.requests[0].reasonCode").value("WRONG_TIME"));

        approve(manager, storeId, requestId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("APPROVED"))
                .andExpect(jsonPath("$.item.clockInAt").value("2030-01-07T09:00:00"))
                .andExpect(jsonPath("$.item.late").value(false))
                .andExpect(jsonPath("$.item.pendingRequest").value(nullValue()));
        approve(owner, storeId, requestId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("T012"));
        history(employee, storeId, record)
                .andExpect(jsonPath("$.histories.length()").value(2))
                .andExpect(jsonPath("$.histories[0].action").value("REQUESTED"))
                .andExpect(jsonPath("$.histories[1].action").value("APPROVED"))
                .andExpect(jsonPath("$.histories[1].actorRole").value("MANAGER"))
                .andExpect(jsonPath("$.histories[1].correctionMode").value("APPROVAL"))
                .andExpect(jsonPath("$.histories[1].reasonCode").value("WRONG_TIME"));
    }

    @Test
    void approvedAddRequestCreatesRecordAndPendingStaysAfterModeChange() throws Exception {
        setCorrectionMode(owner, storeId, "APPROVAL");
        Long schedule = createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        now(LATER);

        Long requestId = requestIdOf(add(employee, storeId, null, schedule, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.result").value("PENDING"))
                .andExpect(jsonPath("$.item.attendanceId").value(nullValue()))
                .andExpect(jsonPath("$.item.pendingRequest.type").value("ADD")));
        // 같은 일정에 또 추가 요청할 수 없다
        add(employee, storeId, null, schedule, "2030-01-08T09:00:00", "2030-01-08T17:00:00")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("T010"));

        // 설정을 바꿔도 이미 들어온 요청은 그대로 처리할 수 있다
        setCorrectionMode(owner, storeId, "IMMEDIATE");
        approve(owner, storeId, requestId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.item.source").value("MANUAL"))
                .andExpect(jsonPath("$.item.status").value("COMPLETED"))
                .andExpect(jsonPath("$.request.attendanceId").value(notNullValue()));
    }

    @Test
    void recordReviewedByManagerNeedsApprovalEvenInImmediateMode() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long record = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        now(LATER);

        correct(owner, storeId, record, "2030-01-07T09:05:00", "2030-01-07T18:00:00")
                .andExpect(jsonPath("$.result").value("APPLIED"))
                .andExpect(jsonPath("$.item.managerReviewed").value(true));

        correct(employee, storeId, record, "2030-01-07T09:00:00", "2030-01-07T18:00:00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("PENDING"))
                .andExpect(jsonPath("$.pendingReason").value("MANAGER_REVIEWED"))
                .andExpect(jsonPath("$.request.pendingReason").value("MANAGER_REVIEWED"))
                .andExpect(jsonPath("$.item.clockInAt").value("2030-01-07T09:05:00"));
    }

    @Test
    void onePendingRequestPerRecordAndRequesterCanCancel() throws Exception {
        setCorrectionMode(owner, storeId, "APPROVAL");
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long record = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        now(LATER);
        Long first = requestIdOf(correct(employee, storeId, record, "2030-01-07T09:00:00", "2030-01-07T18:00:00"));

        correct(employee, storeId, record, "2030-01-07T09:01:00", "2030-01-07T18:00:00")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("T010"));
        // 대기 요청이 있는 기록은 관리자도 요청을 먼저 처리해야 한다
        correct(owner, storeId, record, "2030-01-07T09:01:00", "2030-01-07T18:00:00")
                .andExpect(jsonPath("$.code").value("T010"));
        revert(owner, storeId, record).andExpect(jsonPath("$.code").value("T010"));

        cancel(other, storeId, first)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("T011"));
        cancel(employee, storeId, first)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("CANCELLED"));
        cancel(employee, storeId, first).andExpect(jsonPath("$.code").value("T012"));

        Long second = requestIdOf(correct(employee, storeId, record, "2030-01-07T09:00:00", "2030-01-07T18:00:00")
                .andExpect(jsonPath("$.result").value("PENDING")));
        reject(owner, storeId, second)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("REJECTED"))
                .andExpect(jsonPath("$.request.decisionNote").value("근무표와 달라요"));
        getAs(employee, attendancesUrl(storeId) + "/me/correction-requests?from=2030-01-01&to=2030-01-31")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].status", hasItem("CANCELLED")))
                .andExpect(jsonPath("$[*].status", hasItem("REJECTED")));
    }

    @Test
    void managerFollowsEmployeeRulesForOwnRecordAndCannotApproveIt() throws Exception {
        setCorrectionMode(owner, storeId, "APPROVAL");
        createSchedule(owner, storeId, managerMemberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        Long managerRecord = punch(manager, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        Long employeeRecord = punch(employee, storeId, "2030-01-08T09:10:00", "2030-01-08T18:00:00");
        Long ownerRecord = punch(owner, storeId, "2030-01-09T10:00:00", "2030-01-09T12:00:00");
        now(LATER);

        Long requestId = requestIdOf(correct(manager, storeId, managerRecord, "2030-01-07T09:00:00",
                "2030-01-07T18:00:00").andExpect(jsonPath("$.result").value("PENDING")));
        approve(manager, storeId, requestId)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("T013"));
        approve(owner, storeId, requestId).andExpect(status().isOk());

        // 다른 직원 기록은 매장 모드와 관계없이 바로 반영 (관리자가 확인한 기록이 된다)
        correct(manager, storeId, employeeRecord, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(jsonPath("$.result").value("APPLIED"))
                .andExpect(jsonPath("$.item.managerReviewed").value(true));
        // 사장님은 본인 기록도 바로 반영
        correct(owner, storeId, ownerRecord, "2030-01-09T09:30:00", "2030-01-09T12:00:00")
                .andExpect(jsonPath("$.result").value("APPLIED"))
                .andExpect(jsonPath("$.item.managerReviewed").value(false));
    }

    @Test
    void managerCannotTouchOwnerRecordsButCanTouchOtherManagers() throws Exception {
        Long secondManager = createUser();
        addActiveManager(storeId, owner, secondManager);
        Long ownerRecord = punch(owner, storeId, "2030-01-07T09:00:00", "2030-01-07T12:00:00");
        Long managerRecord = punch(secondManager, storeId, "2030-01-07T09:00:00", "2030-01-07T12:00:00");
        now(LATER);

        correct(manager, storeId, ownerRecord, "2030-01-07T09:00:00", "2030-01-07T13:00:00")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("C005"));
        revert(manager, storeId, ownerRecord)
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("C005"));
        add(manager, storeId, memberIdOf(storeId, owner), null, "2030-01-08T09:00:00", "2030-01-08T12:00:00")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("C005"));

        // 매니저끼리는 된다
        correct(manager, storeId, managerRecord, "2030-01-07T09:00:00", "2030-01-07T13:00:00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("APPLIED"));
        revert(manager, storeId, managerRecord).andExpect(status().isOk());
    }

    @Test
    void permissionsAndOtherStoreResourcesAre404() throws Exception {
        Long record = punch(employee, storeId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");
        Long sameStoreSchedule = createSchedule(owner, storeId, otherMemberId, "2030-01-08T09:00:00",
                "2030-01-08T18:00:00", 60);

        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);
        Long outsider = createUser();
        Long outsiderMemberId = addActiveEmployee(otherStore, otherOwner, outsider);
        Long otherStoreSchedule = createSchedule(otherOwner, otherStore, outsiderMemberId, "2030-01-08T09:00:00",
                "2030-01-08T18:00:00", 60);
        Long otherStoreRecord = punch(outsider, otherStore, "2030-01-07T09:00:00", "2030-01-07T18:00:00");
        setCorrectionMode(otherOwner, otherStore, "APPROVAL");
        now(LATER);
        Long otherStoreRequest = requestIdOf(correct(outsider, otherStore, otherStoreRecord, "2030-01-07T08:50:00",
                "2030-01-07T18:00:00"));

        // 직원: 다른 직원 기록은 없는 것처럼, 관리 기능은 403
        correct(other, storeId, record, "2030-01-07T09:00:00", "2030-01-07T17:00:00")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("T004"));
        history(other, storeId, record).andExpect(status().isNotFound());
        revert(employee, storeId, record).andExpect(status().isForbidden());
        approve(employee, storeId, otherStoreRequest).andExpect(status().isForbidden());
        pending(employee, storeId).andExpect(status().isForbidden());
        add(employee, storeId, otherMemberId, null, "2030-01-09T09:00:00", "2030-01-09T10:00:00")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("C005"));
        add(employee, storeId, null, sameStoreSchedule, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("W001"));
        // 소속이 아닌 매장
        correct(outsider, storeId, record, "2030-01-07T09:00:00", "2030-01-07T17:00:00")
                .andExpect(status().isForbidden());

        // 다른 매장 id는 404
        correct(owner, storeId, otherStoreRecord, "2030-01-07T09:00:00", "2030-01-07T17:00:00")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("T004"));
        revert(owner, storeId, otherStoreRecord).andExpect(jsonPath("$.code").value("T004"));
        history(owner, storeId, otherStoreRecord).andExpect(jsonPath("$.code").value("T004"));
        approve(owner, storeId, otherStoreRequest)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("T011"));
        reject(owner, storeId, otherStoreRequest).andExpect(jsonPath("$.code").value("T011"));
        add(owner, storeId, outsiderMemberId, null, "2030-01-09T09:00:00", "2030-01-09T10:00:00")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("M005"));
        add(employee, storeId, null, otherStoreSchedule, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("W001"));
    }

    @Test
    void invalidTimesAreRejected() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long scheduled = punch(employee, storeId, "2030-01-07T08:55:00", "2030-01-07T18:00:00");
        Long unscheduled = punch(employee, storeId, "2030-01-08T10:00:00", "2030-01-08T12:00:00");
        Long working = punch(employee, storeId, "2030-01-10T11:00:00", null);
        now(LATER);

        expectError(correct(employee, storeId, scheduled, "2030-01-07T18:00:00", "2030-01-07T09:00:00"), "T005");
        expectError(correct(employee, storeId, scheduled, "2030-01-07T08:55:00", "2030-01-10T12:01:00"), "T006");
        expectError(correct(employee, storeId, scheduled, "2030-01-07T07:59:00", "2030-01-07T18:00:00"), "T007");
        expectError(correct(employee, storeId, scheduled, "2030-01-07T08:55:00", "2030-01-08T00:01:00"), "T007");
        expectError(correct(employee, storeId, unscheduled, "2030-01-08T10:00:00", "2030-01-09T02:01:00"), "T007");
        // 같은 직원의 다른 기록과 겹침. 맞닿는 것은 괜찮다
        expectError(correct(employee, storeId, unscheduled, "2030-01-07T17:00:00", "2030-01-07T19:00:00"), "T008");
        correct(employee, storeId, unscheduled, "2030-01-07T18:00:00", "2030-01-07T19:00:00")
                .andExpect(status().isOk());
        // 지금 근무 중인 기록, 근무 중인 구간과 겹치는 추가
        expectError(correct(employee, storeId, working, "2030-01-10T11:00:00", "2030-01-10T11:30:00"), "T009");
        expectError(add(employee, storeId, null, null, "2030-01-10T10:30:00", "2030-01-10T11:30:00"), "T008");

        // 다른 대기 요청과 겹침
        setCorrectionMode(owner, storeId, "APPROVAL");
        correct(employee, storeId, unscheduled, "2030-01-09T10:00:00", "2030-01-09T12:00:00")
                .andExpect(jsonPath("$.result").value("PENDING"));
        expectError(add(employee, storeId, null, null, "2030-01-09T11:00:00", "2030-01-09T13:00:00"), "T008");
    }

    @Test
    void closedMonthCannotBeCorrectedByAnyone() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long january = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        Long february = punch(employee, storeId, "2030-02-01T10:00:00", "2030-02-01T12:00:00");
        now("2030-02-05T12:00:00");
        postAs(owner, closingsUrl(storeId), "{\"yearMonth\":\"2030-01\"}").andExpect(status().isCreated());

        expectError(correct(owner, storeId, january, "2030-01-07T09:00:00", "2030-01-07T18:00:00"), "K001");
        expectError(correct(employee, storeId, january, "2030-01-07T09:00:00", "2030-01-07T18:00:00"), "K001");
        expectError(add(owner, storeId, memberId, null, "2030-01-20T10:00:00", "2030-01-20T12:00:00"), "K001");
        expectError(revert(manager, storeId, january), "K001");
        // 마감된 달로 옮겨 넣는 것도 안 된다
        expectError(correct(employee, storeId, february, "2030-01-31T22:00:00", "2030-02-01T02:00:00"), "K001");
        correct(employee, storeId, february, "2030-02-01T09:00:00", "2030-02-01T12:00:00").andExpect(status().isOk());
    }

    @Test
    void revertRestoresOriginalOrVoidsAddedRecord() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        Long absentDay = createSchedule(owner, storeId, memberId, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        Long record = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        now(LATER);

        expectError(revert(owner, storeId, record), "T014");
        correct(employee, storeId, record, "2030-01-07T09:00:00", "2030-01-07T18:00:00")
                .andExpect(jsonPath("$.item.late").value(false));
        revert(manager, storeId, record)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voided").value(false))
                .andExpect(jsonPath("$.item.clockInAt").value("2030-01-07T09:10:00"))
                .andExpect(jsonPath("$.item.late").value(true))
                .andExpect(jsonPath("$.item.corrected").value(false))
                .andExpect(jsonPath("$.item.managerReviewed").value(true));

        Long added = longAt(add(employee, storeId, null, absentDay, "2030-01-08T09:00:00", "2030-01-08T18:00:00"),
                "$.item.attendanceId");
        revert(owner, storeId, added)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.voided").value(true))
                .andExpect(jsonPath("$.item.attendanceId").value(nullValue()))
                .andExpect(jsonPath("$.item.status").value("ABSENT"));
        getAs(owner, attendancesUrl(storeId) + "?from=2030-01-07&to=2030-01-08")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].attendanceId").value(nullValue()));
        history(owner, storeId, added)
                .andExpect(jsonPath("$.voided").value(true))
                .andExpect(jsonPath("$.histories[0].action").value("ADDED"))
                .andExpect(jsonPath("$.histories[1].action").value("VOIDED"))
                .andExpect(jsonPath("$.histories[1].afterClockInAt").value(nullValue()));
        expectError(correct(employee, storeId, added, "2030-01-08T09:00:00", "2030-01-08T17:00:00"), "T004");
        // 무효 처리한 뒤 같은 일정에 다시 추가할 수 있다
        add(employee, storeId, null, absentDay, "2030-01-08T09:00:00", "2030-01-08T18:00:00")
                .andExpect(status().isCreated());

        // 일정 없이 추가한 기록을 무효로 하면 근무 항목이 사라진다
        Long unscheduled = longAt(add(employee, storeId, null, null, "2030-01-09T10:00:00", "2030-01-09T12:00:00"),
                "$.item.attendanceId");
        revert(owner, storeId, unscheduled)
                .andExpect(jsonPath("$.voided").value(true))
                .andExpect(jsonPath("$.item").value(nullValue()));
    }

    @Test
    void managerCorrectsRecordOfMemberWhoLeft() throws Exception {
        Long record = punch(employee, storeId, "2030-01-07T09:00:00", "2030-01-07T12:00:00");
        now(LATER);
        postAs(owner, membersUrl(storeId) + "/" + memberId + "/resign").andExpect(status().isOk());

        correct(manager, storeId, record, "2030-01-07T09:00:00", "2030-01-07T13:00:00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("APPLIED"));
    }

    @Test
    void ownerChoosesCorrectionMode() throws Exception {
        String url = "/api/v1/stores/" + storeId + "/attendance-settings";
        getAs(manager, url).andExpect(jsonPath("$.correctionMode").value("IMMEDIATE"));

        setCorrectionMode(owner, storeId, "APPROVAL");
        // correctionMode를 빼면 지금 설정을 유지한다
        patchAs(owner, url, "{\"lateGraceMinutes\":10,\"earlyLeaveGraceMinutes\":5}")
                .andExpect(jsonPath("$.correctionMode").value("APPROVAL"))
                .andExpect(jsonPath("$.lateGraceMinutes").value(10));
        patchAs(manager, url, "{\"lateGraceMinutes\":5,\"earlyLeaveGraceMinutes\":5,\"correctionMode\":\"IMMEDIATE\"}")
                .andExpect(status().isForbidden());
        patchAs(owner, url, "{\"lateGraceMinutes\":5,\"earlyLeaveGraceMinutes\":5,\"correctionMode\":\"AUTO\"}")
                .andExpect(status().isBadRequest());
    }

    private static void expectError(ResultActions result, String code) throws Exception {
        result.andExpect(jsonPath("$.code").value(code));
    }
}
