package com.seungwon.hrreward.shiftswap.controller;

import com.seungwon.hrreward.shiftswap.ShiftSwapApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 대타 규칙·권한. 시계: 2030-01-10(목) 07:00, A의 근무: 2030-01-15(화) 09:00~18:00.
 * 올리기는 본인 근무(관리자는 아무 근무), 받기는 같은 매장 ACTIVE 구성원 중 겹치는 근무가 없는 사람, 먼저 받은 사람이 가져간다
 */
class ShiftSwapControllerTest extends ShiftSwapApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long manager;
    private Long a;
    private Long b;
    private Long c;
    private Long memberA;
    private Long memberB;
    private Long memberC;
    private Long ownerMember;
    private Long schedule;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        ownerMember = memberIdOf(storeId, owner);
        manager = createUser();
        addActiveManager(storeId, owner, manager);
        a = createUser();
        b = createUser();
        c = createUser();
        memberA = addActiveEmployee(storeId, owner, a);
        memberB = addActiveEmployee(storeId, owner, b);
        memberC = addActiveEmployee(storeId, owner, c);
        now("2030-01-10T07:00:00");
        schedule = createSchedule(owner, storeId, memberA, "2030-01-15T09:00:00", "2030-01-15T18:00:00", 60);
    }

    // ---- 올리기 ----

    @Test
    void employeeOpensOwnShift() throws Exception {
        openSwap(a, storeId, schedule)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.scheduleId").value(schedule))
                .andExpect(jsonPath("$.shiftStartAt").value("2030-01-15T09:00:00"))
                .andExpect(jsonPath("$.workMinutes").value(480))
                .andExpect(jsonPath("$.originalMemberId").value(memberA))
                .andExpect(jsonPath("$.requestedAt").value("2030-01-10T07:00:00"))
                .andExpect(jsonPath("$.takerMemberId").value(nullValue()));

        // 근무표·내 근무에 "대타 구하는 중"으로 보인다
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].swap.status").value("OPEN"))
                .andExpect(jsonPath("$[0].swap.originalMemberId").value(memberA));
        getAs(a, schedulesUrl(storeId) + "/me?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].swap.status").value("OPEN"));
    }

    @Test
    void employeeCannotOpenOthersShiftAndItLooksMissing() throws Exception {
        openSwap(b, storeId, schedule).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("W001"));
    }

    @Test
    void managerAndOwnerOpenOnBehalf() throws Exception {
        Long swapId = openSwapOk(manager, storeId, schedule);
        Long other = createSchedule(owner, storeId, memberB, "2030-01-16T09:00:00", "2030-01-16T18:00:00");

        openSwap(owner, storeId, other).andExpect(status().isCreated())
                .andExpect(jsonPath("$.originalMemberId").value(memberB));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT requested_by FROM shift_swap_requests WHERE id = ?", Long.class, swapId)).isEqualTo(manager);
    }

    @Test
    void secondOpenOnSameShiftIsRejected() throws Exception {
        openSwapOk(a, storeId, schedule);

        openSwap(manager, storeId, schedule).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W007"));
    }

    @Test
    void startedShiftCannotBeOpened() throws Exception {
        now("2030-01-15T09:00:00");

        openSwap(a, storeId, schedule).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W009"));
    }

    // 마감은 끝난 달만 되므로 실제로는 시작 전 근무가 마감 기간에 있을 수 없지만, 일정 쪽 검사가 막는지 확인한다
    @Test
    void closedPeriodCannotBeOpenedOrTaken() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        closeJanuary();

        openSwap(manager, storeId, schedule).andExpect(jsonPath("$.code").value("K001"));
        take(b, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("K001"));
    }

    @Test
    void shiftWithAttendanceCannotBeOpened() throws Exception {
        now("2030-01-15T08:30:00");
        clockInOk(a, storeId);

        openSwap(a, storeId, schedule).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W005"));
    }

    @Test
    void otherStoreScheduleIsNotFound() throws Exception {
        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);

        openSwap(otherOwner, otherStore, schedule).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("W001"));
    }

    // ---- 목록·받기 ----

    @Test
    void openListMarksOwnAndOverlappingShifts() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        createSchedule(owner, storeId, memberB, "2030-01-15T17:00:00", "2030-01-15T22:00:00");

        getAs(a, swapsUrl(storeId) + "/open")
                .andExpect(jsonPath("$[0].swapId").value(swapId))
                .andExpect(jsonPath("$[0].takeable").value(false))
                .andExpect(jsonPath("$[0].blockReason").value("OWN_SHIFT"));
        getAs(b, swapsUrl(storeId) + "/open")
                .andExpect(jsonPath("$[0].takeable").value(false))
                .andExpect(jsonPath("$[0].blockReason").value("OVERLAP"));
        getAs(c, swapsUrl(storeId) + "/open")
                .andExpect(jsonPath("$[0].takeable").value(true))
                .andExpect(jsonPath("$[0].blockReason").value(nullValue()))
                .andExpect(jsonPath("$[0].originalMemberId").value(memberA));
    }

    @Test
    void takeMovesShiftToTakerImmediately() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);

        take(b, storeId, swapId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TAKEN"))
                .andExpect(jsonPath("$.takerMemberId").value(memberB))
                .andExpect(jsonPath("$.takenAt").value("2030-01-10T07:00:00"));

        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].memberId").value(memberB))
                .andExpect(jsonPath("$[0].swap.status").value("TAKEN"))
                .andExpect(jsonPath("$[0].swap.originalMemberId").value(memberA));
        getAs(c, swapsUrl(storeId) + "/open").andExpect(jsonPath("$.length()").value(0));
        // 원래 담당자의 내 근무에서는 빠지고, 받은 사람에게 보인다
        getAs(a, schedulesUrl(storeId) + "/me?from=2030-01-15&to=2030-01-15").andExpect(jsonPath("$.length()").value(0));
        getAs(b, schedulesUrl(storeId) + "/me?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].scheduleId").value(schedule));
    }

    @Test
    void ownerAndManagerCanTake() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);

        take(owner, storeId, swapId).andExpect(status().isOk());

        assertThat(assigneeOf(schedule)).isEqualTo(ownerMember);
    }

    @Test
    void ownShiftCannotBeTaken() throws Exception {
        Long swapId = openSwapOk(manager, storeId, schedule);

        take(a, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W010"));
    }

    @Test
    void overlappingTakerIsRejected() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        createSchedule(owner, storeId, memberB, "2030-01-15T17:00:00", "2030-01-15T22:00:00");

        take(b, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W003"));
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
        assertThat(statusOf(swapId)).isEqualTo("OPEN");
    }

    @Test
    void backToBackShiftIsNotOverlap() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        createSchedule(owner, storeId, memberB, "2030-01-15T18:00:00", "2030-01-15T22:00:00");

        take(b, storeId, swapId).andExpect(status().isOk());
    }

    @Test
    void secondTakerGetsAlreadyHandled() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());

        take(c, storeId, swapId).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("W008"))
                .andExpect(jsonPath("$.message").value("이미 처리된 대타 요청입니다."));
        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
    }

    // 시작 시각이 지나면 받기는 W009이고 DB는 OPEN 그대로, 조회하면 EXPIRED (DB 확정은 마감 때)
    @Test
    void startedShiftCannotBeTakenAndLooksExpired() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        now("2030-01-15T09:00:00");

        take(b, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W009"));

        assertThat(statusOf(swapId)).isEqualTo("OPEN");
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
        getAs(a, swapsUrl(storeId) + "/me?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].status").value("EXPIRED"))
                .andExpect(jsonPath("$[0].expiredAt").value("2030-01-15T09:00:00"));
        getAs(c, swapsUrl(storeId) + "/open").andExpect(jsonPath("$.length()").value(0));
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].swap").value(nullValue()));
    }

    @Test
    void shiftCannotBeTakenAfterOriginalClockedIn() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        now("2030-01-15T08:30:00");
        clockInOk(a, storeId);

        take(b, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W005"));
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
    }

    @Test
    void leftMemberCannotTake() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        postAs(owner, membersUrl(storeId) + "/" + memberB + "/resign").andExpect(status().isOk());

        take(b, storeId, swapId).andExpect(status().isForbidden());
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
    }

    @Test
    void takenShiftClocksInForTaker() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());
        now("2030-01-15T08:55:00");

        clockIn(a, storeId).andExpect(status().isCreated()).andExpect(jsonPath("$.scheduleId").value(nullValue()));
        clockIn(b, storeId).andExpect(status().isCreated()).andExpect(jsonPath("$.scheduleId").value(schedule));
    }

    @Test
    void otherStoreSwapIsNotFound() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);

        take(otherOwner, otherStore, swapId).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("W006"));
    }

    // ---- 받기 전 확인 ----

    @Test
    void previewWarnsWhenWeeklyHolidayAllowanceStarts() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        // C의 그 주(1/14 월 ~ 1/20 일): 7시간. 받으면 +8시간 = 15시간
        createSchedule(owner, storeId, memberC, "2030-01-14T09:00:00", "2030-01-14T16:00:00");
        // 다른 주 근무는 세지 않는다
        createSchedule(owner, storeId, memberC, "2030-01-21T09:00:00", "2030-01-21T18:00:00");

        getAs(c, swapsUrl(storeId) + "/" + swapId + "/take-preview")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").value("2030-01-14"))
                .andExpect(jsonPath("$.weekMinutesBefore").value(420))
                .andExpect(jsonPath("$.weekMinutesAfter").value(900))
                .andExpect(jsonPath("$.warnings[0]").value("NEW_WEEKLY_HOLIDAY"));
        getAs(b, swapsUrl(storeId) + "/" + swapId + "/take-preview")
                .andExpect(jsonPath("$.weekMinutesAfter").value(480))
                .andExpect(jsonPath("$.warnings.length()").value(0));
    }

    @Test
    void previewWarnsOver52HoursButTakeIsAllowed() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        // C: 월·수·목·금·토 각 9시간 = 45시간 → 받으면 53시간
        for (String day : new String[]{"14", "16", "17", "18", "19"}) {
            createSchedule(owner, storeId, memberC, "2030-01-" + day + "T08:00:00", "2030-01-" + day + "T17:00:00");
        }

        getAs(c, swapsUrl(storeId) + "/" + swapId + "/take-preview")
                .andExpect(jsonPath("$.weekMinutesAfter").value(53 * 60))
                .andExpect(jsonPath("$.warnings.length()").value(1))
                .andExpect(jsonPath("$.warnings[0]").value("OVER_52_HOURS"));
        take(c, storeId, swapId).andExpect(status().isOk());
    }

    @Test
    void previewOfHandledRequestFails() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());

        getAs(c, swapsUrl(storeId) + "/" + swapId + "/take-preview").andExpect(jsonPath("$.code").value("W008"));
    }

    // ---- 취소 ----

    @Test
    void requesterOriginalAndManagerCanCancel() throws Exception {
        Long byOwnSelf = openSwapOk(a, storeId, schedule);
        cancelSwap(a, storeId, byOwnSelf).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelReason").value("USER"))
                .andExpect(jsonPath("$.cancelledAt").value("2030-01-10T07:00:00"));

        // 관리자가 대신 올린 것을 원래 담당자가 취소
        Long byManager = openSwapOk(manager, storeId, schedule);
        cancelSwap(a, storeId, byManager).andExpect(status().isOk());

        // 직원이 올린 것을 관리자가 취소
        Long again = openSwapOk(a, storeId, schedule);
        cancelSwap(manager, storeId, again).andExpect(status().isOk());
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
    }

    @Test
    void otherEmployeeCannotCancel() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);

        cancelSwap(b, storeId, swapId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("W012"));
        assertThat(statusOf(swapId)).isEqualTo("OPEN");
    }

    @Test
    void takenOrStartedRequestCannotBeCancelled() throws Exception {
        Long taken = openSwapOk(a, storeId, schedule);
        take(b, storeId, taken).andExpect(status().isOk());
        cancelSwap(a, storeId, taken).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W008"));

        Long other = createSchedule(owner, storeId, memberA, "2030-01-16T09:00:00", "2030-01-16T18:00:00");
        Long started = openSwapOk(a, storeId, other);
        now("2030-01-16T09:00:00");
        cancelSwap(a, storeId, started).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W009"));
        assertThat(statusOf(started)).isEqualTo("OPEN");
    }

    // ---- 되돌리기 ----

    @Test
    void managerRevertsTakenShiftToOriginal() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());
        now("2030-01-11T10:00:00");

        revert(manager, storeId, swapId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REVERTED"))
                .andExpect(jsonPath("$.revertedAt").value("2030-01-11T10:00:00"))
                .andExpect(jsonPath("$.takerMemberId").value(memberB));

        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].swap").value(nullValue()));
        // 되돌린 뒤 다시 올릴 수 있다
        openSwap(a, storeId, schedule).andExpect(status().isCreated());
    }

    @Test
    void employeeCannotRevert() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());

        revert(a, storeId, swapId).andExpect(status().isForbidden());
        revert(b, storeId, swapId).andExpect(status().isForbidden());
    }

    @Test
    void onlyTakenBeforeStartCanBeReverted() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        revert(owner, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W011"));

        take(b, storeId, swapId).andExpect(status().isOk());
        now("2030-01-15T09:00:00");
        revert(owner, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W009"));
        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
    }

    @Test
    void revertIsRejectedWhenOriginalNowHasOverlappingShift() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());
        createSchedule(owner, storeId, memberA, "2030-01-15T12:00:00", "2030-01-15T20:00:00");

        revert(owner, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W003"));
        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
    }

    @Test
    void revertIsRejectedWhenOriginalLeft() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());
        postAs(owner, membersUrl(storeId) + "/" + memberA + "/resign").andExpect(status().isOk());

        revert(owner, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("M001"));
    }

    @Test
    void revertIsRejectedWhenTakerClockedIn() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());
        now("2030-01-15T08:30:00");
        clockInOk(b, storeId);

        revert(owner, storeId, swapId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W005"));
    }

    // A→B 확정 뒤 B가 다시 올려 C가 받으면, 되돌릴 수 있는 건 마지막 확정(B→C)뿐이다
    @Test
    void onlyLatestTakenSwapCanBeReverted() throws Exception {
        Long first = openSwapOk(a, storeId, schedule);
        take(b, storeId, first).andExpect(status().isOk());
        Long second = openSwapOk(b, storeId, schedule);
        take(c, storeId, second).andExpect(status().isOk());

        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].swap.swapId").value(second))
                .andExpect(jsonPath("$[0].swap.originalMemberId").value(memberB));
        revert(owner, storeId, first).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("W011"));
        revert(owner, storeId, second).andExpect(status().isOk());
        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
        getAs(owner, schedulesUrl(storeId) + "?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].swap.swapId").value(first));
    }

    // ---- 일정 수정·삭제·복사·퇴사 ----

    @Test
    void scheduleUpdateCancelsOpenRequest() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);

        putAs(owner, schedulesUrl(storeId) + "/" + schedule,
                scheduleUpdateJson("2030-01-15T10:00:00", "2030-01-15T18:00:00", 60))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.swap").value(nullValue()));

        getAs(a, swapsUrl(storeId) + "/me?from=2030-01-15&to=2030-01-15")
                .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$[0].cancelReason").value("SCHEDULE_CHANGED"))
                .andExpect(jsonPath("$[0].cancelledByName").value(nullValue()));
        take(b, storeId, swapId).andExpect(jsonPath("$.code").value("W008"));
    }

    @Test
    void takenScheduleCanStillBeUpdatedByManager() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());

        putAs(owner, schedulesUrl(storeId) + "/" + schedule,
                scheduleUpdateJson("2030-01-15T10:00:00", "2030-01-15T18:00:00", 60))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(memberB))
                .andExpect(jsonPath("$.swap.status").value("TAKEN"));
        assertThat(statusOf(swapId)).isEqualTo("TAKEN");
    }

    @Test
    void scheduleDeleteCancelsOpenAndKeepsHistory() throws Exception {
        Long open = openSwapOk(a, storeId, schedule);
        Long other = createSchedule(owner, storeId, memberA, "2030-01-16T09:00:00", "2030-01-16T18:00:00");
        Long taken = openSwapOk(a, storeId, other);
        take(b, storeId, taken).andExpect(status().isOk());

        deleteAs(owner, schedulesUrl(storeId) + "/" + schedule).andExpect(status().isNoContent());
        deleteAs(owner, schedulesUrl(storeId) + "/" + other).andExpect(status().isNoContent());

        getAs(owner, swapsUrl(storeId) + "?from=2030-01-15&to=2030-01-16")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].swapId").value(open))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$[0].cancelReason").value("SCHEDULE_DELETED"))
                .andExpect(jsonPath("$[0].scheduleId").value(nullValue()))
                .andExpect(jsonPath("$[0].shiftStartAt").value("2030-01-15T09:00:00"))
                .andExpect(jsonPath("$[1].swapId").value(taken))
                .andExpect(jsonPath("$[1].status").value("TAKEN"))
                .andExpect(jsonPath("$[1].scheduleId").value(nullValue()));
        revert(owner, storeId, taken).andExpect(jsonPath("$.code").value("W011"));
    }

    @Test
    void copyPreviousWeekGivesTakenShiftBackToOriginal() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());
        Long ordinary = createSchedule(owner, storeId, memberB, "2030-01-16T09:00:00", "2030-01-16T18:00:00");

        postAs(owner, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-01-21\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(2));

        assertThat(assigneeAt("2030-01-22 09:00:00")).isEqualTo(memberA);
        assertThat(assigneeAt("2030-01-23 09:00:00")).isEqualTo(memberB);
        assertThat(assigneeOf(ordinary)).isEqualTo(memberB);
    }

    @Test
    void copyPreviousWeekSkipsTakenShiftWhenOriginalLeft() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);
        take(b, storeId, swapId).andExpect(status().isOk());
        postAs(owner, membersUrl(storeId) + "/" + memberA + "/resign").andExpect(status().isOk());

        postAs(owner, schedulesUrl(storeId) + "/copy-previous-week", "{\"weekStart\":\"2030-01-21\"}")
                .andExpect(jsonPath("$.createdCount").value(0))
                .andExpect(jsonPath("$.skippedCount").value(1));
    }

    @Test
    void memberLeavingCancelsTheirOpenRequests() throws Exception {
        Long swapId = openSwapOk(a, storeId, schedule);

        postAs(a, "/api/v1/stores/" + storeId + "/leave").andExpect(status().isNoContent());

        assertThat(statusOf(swapId)).isEqualTo("CANCELLED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT cancel_reason FROM shift_swap_requests WHERE id = ?", String.class, swapId)).isEqualTo("MEMBER_LEFT");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM work_schedules WHERE id = ?", Integer.class, schedule)).isZero();
    }

    // ---- 내역 ----

    @Test
    void myHistoryHasRequestsIPostedOrTookAndStoreHistoryIsForManagers() throws Exception {
        Long mine = openSwapOk(a, storeId, schedule);
        take(b, storeId, mine).andExpect(status().isOk());
        Long cSchedule = createSchedule(owner, storeId, memberC, "2030-01-16T09:00:00", "2030-01-16T18:00:00");
        Long others = openSwapOk(c, storeId, cSchedule);

        getAs(a, swapsUrl(storeId) + "/me?from=2030-01-14&to=2030-01-20")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].swapId").value(mine));
        getAs(b, swapsUrl(storeId) + "/me?from=2030-01-14&to=2030-01-20")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].takerMemberId").value(memberB));
        getAs(manager, swapsUrl(storeId) + "?from=2030-01-14&to=2030-01-20")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].swapId").value(others));
        getAs(a, swapsUrl(storeId) + "?from=2030-01-14&to=2030-01-20").andExpect(status().isForbidden());
        getAs(manager, swapsUrl(storeId) + "?from=2030-01-01&to=2030-02-12")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("C001"));
    }

    private void closeJanuary() {
        jdbcTemplate.update("""
                INSERT INTO attendance_closings (store_id, period_start, period_end, closed_by, closed_at, created_at, updated_at)
                VALUES (?, '2030-01-01', '2030-01-31', ?, NOW(6), NOW(6), NOW(6))
                """, storeId, owner);
    }

    private Long assigneeAt(String startAt) {
        return jdbcTemplate.queryForObject(
                "SELECT store_member_id FROM work_schedules WHERE start_at = ?", Long.class, startAt);
    }
}
