package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.attendance.service.AttendanceService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.dto.request.ScheduleCreateRequest;
import com.seungwon.hrreward.schedule.service.ScheduleService;
import com.seungwon.hrreward.shiftswap.ShiftSwapApiTestSupport;
import com.seungwon.hrreward.shiftswap.service.ShiftSwapService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 퇴사 ↔ 같은 직원 행을 잠그는 쓰기 (#50). 한쪽을 커밋하지 않고 잡아 둔 채 다른 쪽을 시작해,
 * 기다린 쪽이 락을 얻은 뒤 앞의 커밋을 보고 판단하는지 확인한다.
 * 퇴사 리스너(일정 삭제·열린 출근 정리)는 락 뒤 일반 조회로 대상을 찾으므로 퇴사 트랜잭션이 READ COMMITTED여야 한다.
 * 시계: 2030-01-10 07:00, A의 근무 2030-01-15 09:00~18:00 (대타 요청 열림)
 */
class MemberLeftConcurrencyTest extends ShiftSwapApiTestSupport {

    private static final long BLOCKED_CHECK_MILLIS = 500;

    @Autowired
    private StoreMemberService storeMemberService;

    @Autowired
    private ShiftSwapService shiftSwapService;

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private AttendanceService attendanceService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long owner;
    private Long storeId;
    private Long a;
    private Long b;
    private Long memberA;
    private Long memberB;
    private Long schedule;
    private Long swapId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        a = createUser();
        b = createUser();
        memberA = addActiveEmployee(storeId, owner, a);
        memberB = addActiveEmployee(storeId, owner, b);
        now("2030-01-10T07:00:00");
        schedule = createSchedule(owner, storeId, memberA, "2030-01-15T09:00:00", "2030-01-15T18:00:00");
        swapId = openSwapOk(a, storeId, schedule);
    }

    // ---- 원래 담당자 퇴사 ↔ 다른 직원 받기 ----

    // 받기가 먼저면 일정은 이제 B의 것이라 A 퇴사가 지우지 않는다
    @Test
    void originalResignWaitsForInFlightTakeAndKeepsTakersShift() throws Exception {
        CountDownLatch release = hold(() -> shiftSwapService.take(storeId, swapId, b));

        CompletableFuture<?> resign = CompletableFuture.runAsync(() -> storeMemberService.resign(storeId, memberA, owner));
        assertBlockedThenRelease(resign, release);
        resign.get(10, TimeUnit.SECONDS);

        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
        assertThat(statusOf(swapId)).isEqualTo("TAKEN");
        assertThat(scheduleIdOf(swapId)).isEqualTo(schedule);
        assertThat(memberStatusOf(memberA)).isEqualTo("LEFT");
    }

    // 본인 나가기도 같다
    @Test
    void originalLeaveWaitsForInFlightTakeAndKeepsTakersShift() throws Exception {
        CountDownLatch release = hold(() -> shiftSwapService.take(storeId, swapId, b));

        CompletableFuture<?> leave = CompletableFuture.runAsync(() -> storeMemberService.leave(storeId, a));
        assertBlockedThenRelease(leave, release);
        leave.get(10, TimeUnit.SECONDS);

        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
        assertThat(statusOf(swapId)).isEqualTo("TAKEN");
    }

    // 퇴사가 먼저면 A의 일정이 지워지고 열린 요청은 자동 취소되어 받기는 W008
    @Test
    void takeWaitsForInFlightOriginalResignAndIsRejected() throws Exception {
        CountDownLatch release = hold(() -> storeMemberService.resign(storeId, memberA, owner));

        CompletableFuture<?> take = CompletableFuture.supplyAsync(() -> shiftSwapService.take(storeId, swapId, b));
        assertBlockedThenRelease(take, release);

        assertError(take, ErrorCode.SWAP_NOT_OPEN);
        assertThat(scheduleExists(schedule)).isFalse();
        assertThat(statusOf(swapId)).isEqualTo("CANCELLED");
        assertThat(cancelReasonOf(swapId)).isEqualTo("MEMBER_LEFT");
    }

    // ---- 받는 직원 퇴사 ↔ 받기 ----

    // 받기가 먼저면 B 퇴사가 받은 미래 일정까지 지운다 (원래 담당자로 되돌리지 않는다, 설계 11장 7)
    @Test
    void takerResignWaitsForInFlightTakeAndDeletesTakenShift() throws Exception {
        CountDownLatch release = hold(() -> shiftSwapService.take(storeId, swapId, b));

        CompletableFuture<?> resign = CompletableFuture.runAsync(() -> storeMemberService.resign(storeId, memberB, owner));
        assertBlockedThenRelease(resign, release);
        resign.get(10, TimeUnit.SECONDS);

        assertThat(scheduleExists(schedule)).isFalse();
        assertThat(scheduleCountOf(memberB)).isZero();
        assertThat(statusOf(swapId)).isEqualTo("TAKEN");
        assertThat(scheduleIdOf(swapId)).isNull();
    }

    // 퇴사가 먼저면 받기는 M001, 일정은 A에게 그대로
    @Test
    void takeWaitsForInFlightTakerResignAndIsRejected() throws Exception {
        CountDownLatch release = hold(() -> storeMemberService.resign(storeId, memberB, owner));

        CompletableFuture<?> take = CompletableFuture.supplyAsync(() -> shiftSwapService.take(storeId, swapId, b));
        assertBlockedThenRelease(take, release);

        assertError(take, ErrorCode.INVALID_MEMBER_STATUS);
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
        assertThat(statusOf(swapId)).isEqualTo("OPEN");
    }

    // ---- 퇴사 ↔ 일정 추가 ----

    // 일정 추가가 먼저면 퇴사가 새 일정까지 지운다
    @Test
    void resignWaitsForInFlightScheduleCreateAndDeletesIt() throws Exception {
        CountDownLatch release = hold(() -> scheduleService.create(storeId, new ScheduleCreateRequest(
                memberB, at("2030-01-16T09:00:00"), at("2030-01-16T18:00:00"), 0)));

        CompletableFuture<?> resign = CompletableFuture.runAsync(() -> storeMemberService.resign(storeId, memberB, owner));
        assertBlockedThenRelease(resign, release);
        resign.get(10, TimeUnit.SECONDS);

        assertThat(scheduleCountOf(memberB)).isZero();
    }

    // 퇴사가 먼저면 일정 추가는 M001
    @Test
    void scheduleCreateWaitsForInFlightResignAndIsRejected() throws Exception {
        CountDownLatch release = hold(() -> storeMemberService.resign(storeId, memberB, owner));

        CompletableFuture<?> create = CompletableFuture.supplyAsync(() -> scheduleService.create(storeId,
                new ScheduleCreateRequest(memberB, at("2030-01-16T09:00:00"), at("2030-01-16T18:00:00"), 0)));
        assertBlockedThenRelease(create, release);

        assertError(create, ErrorCode.INVALID_MEMBER_STATUS);
        assertThat(scheduleCountOf(memberB)).isZero();
    }

    // ---- 퇴사 ↔ 출근 ----

    // 출근이 먼저(시작 30분 전)면 퇴사는 열린 출근을 퇴사 시각으로 미퇴근 처리하고, 출근이 연결된 일정은 남긴다
    @Test
    void resignWaitsForInFlightClockInAndClosesIt() throws Exception {
        now("2030-01-15T08:30:00");
        CountDownLatch release = hold(() -> attendanceService.clockIn(storeId, a));

        CompletableFuture<?> resign = CompletableFuture.runAsync(() -> storeMemberService.resign(storeId, memberA, owner));
        assertBlockedThenRelease(resign, release);
        resign.get(10, TimeUnit.SECONDS);

        assertThat(scheduleExists(schedule)).isTrue();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT missed_clock_out_at FROM attendance_records WHERE store_member_id = ?""",
                LocalDateTime.class, memberA)).isEqualTo("2030-01-15T08:30:00");
    }

    // 퇴사가 먼저면 출근은 M001, 일정은 지워진다
    @Test
    void clockInWaitsForInFlightResignAndIsRejected() throws Exception {
        now("2030-01-15T08:30:00");
        CountDownLatch release = hold(() -> storeMemberService.resign(storeId, memberA, owner));

        CompletableFuture<?> clockIn = CompletableFuture.supplyAsync(() -> attendanceService.clockIn(storeId, a));
        assertBlockedThenRelease(clockIn, release);

        assertError(clockIn, ErrorCode.INVALID_MEMBER_STATUS);
        assertThat(scheduleExists(schedule)).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attendance_records", Integer.class)).isZero();
    }

    // 쓰기를 실행하고 커밋하지 않은 채 잡아 둔다. 돌려준 래치를 풀면 커밋한다.
    // 서비스 메서드는 이 트랜잭션에 합류해 자기 격리 설정이 무시되므로, 서비스와 같은 READ COMMITTED로 연다
    private CountDownLatch hold(Runnable write) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        CompletableFuture.runAsync(() ->
                template.executeWithoutResult(status -> {
                    write.run();
                    done.countDown();
                    await(release);
                }));
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        return release;
    }

    // 상대 트랜잭션이 락을 잡고 있는 동안 기다리는지 확인하고, 상대를 커밋시킨다
    private void assertBlockedThenRelease(CompletableFuture<?> waiting, CountDownLatch release)
            throws InterruptedException {
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(waiting).isNotDone();
        release.countDown();
    }

    private boolean scheduleExists(Long scheduleId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM work_schedules WHERE id = ?", Integer.class, scheduleId) == 1;
    }

    private int scheduleCountOf(Long memberId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM work_schedules WHERE store_member_id = ?", Integer.class, memberId);
    }

    private Long scheduleIdOf(Long swap) {
        return jdbcTemplate.queryForObject("SELECT schedule_id FROM shift_swap_requests WHERE id = ?", Long.class, swap);
    }

    private String cancelReasonOf(Long swap) {
        return jdbcTemplate.queryForObject("SELECT cancel_reason FROM shift_swap_requests WHERE id = ?", String.class, swap);
    }

    private String memberStatusOf(Long memberId) {
        return jdbcTemplate.queryForObject("SELECT status FROM store_members WHERE id = ?", String.class, memberId);
    }

    private static LocalDateTime at(String time) {
        return LocalDateTime.parse(time);
    }

    private static void assertError(CompletableFuture<?> future, ErrorCode code) {
        assertThatThrownBy(() -> future.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(code);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("timeout");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
