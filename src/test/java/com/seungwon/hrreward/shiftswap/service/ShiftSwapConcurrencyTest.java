package com.seungwon.hrreward.shiftswap.service;

import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.service.AttendanceService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.dto.request.ScheduleCreateRequest;
import com.seungwon.hrreward.schedule.dto.request.ScheduleUpdateRequest;
import com.seungwon.hrreward.schedule.service.ScheduleService;
import com.seungwon.hrreward.shiftswap.ShiftSwapApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 대타의 동시성. 상태 전이는 모두 그 일정의 현재 담당자 행 락 안에서 일어나므로 같은 일정에 대한 쓰기가 한 줄로 선다.
 * 한쪽 트랜잭션을 커밋하지 않고 잡아 둔 채 다른 쪽을 시작해, 기다린 쪽이 락을 얻은 뒤 앞의 커밋을 보고 판단하는지 확인한다.
 * 시계: 2030-01-10 07:00, A의 근무 2030-01-15 09:00~18:00
 */
class ShiftSwapConcurrencyTest extends ShiftSwapApiTestSupport {

    private static final long BLOCKED_CHECK_MILLIS = 500;
    private static final int TAKERS = 10;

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

    // 10명이 같은 대타를 동시에 받으면 정확히 1명만 가져가고 나머지는 W008
    @RepeatedTest(5)
    void exactlyOneOfManyConcurrentTakersWins() throws Exception {
        List<Long> takers = new ArrayList<>();
        for (int i = 0; i < TAKERS; i++) {
            Long user = createUser();
            addActiveEmployee(storeId, owner, user);
            takers.add(user);
        }

        CountDownLatch ready = new CountDownLatch(TAKERS);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(TAKERS);
        try {
            List<Future<Object>> results = new ArrayList<>();
            for (Long taker : takers) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    await(start);
                    try {
                        return shiftSwapService.take(storeId, swapId, taker).takerMemberId();
                    } catch (BusinessException e) {
                        return e.getErrorCode();
                    }
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> result : results) {
                outcomes.add(result.get(30, TimeUnit.SECONDS));
            }
            Map<Object, Long> counts = outcomes.stream()
                    .collect(Collectors.groupingBy(o -> o instanceof ErrorCode ? o : "WON", Collectors.counting()));
            assertThat(counts).containsExactlyInAnyOrderEntriesOf(Map.of("WON", 1L, ErrorCode.SWAP_NOT_OPEN, (long) TAKERS - 1));

            Long winner = (Long) outcomes.stream().filter(o -> o instanceof Long).findFirst().orElseThrow();
            assertThat(assigneeOf(schedule)).isEqualTo(winner);
            assertThat(statusOf(swapId)).isEqualTo("TAKEN");
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT taker_member_id FROM shift_swap_requests WHERE id = ?", Long.class, swapId)).isEqualTo(winner);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void cancelWaitsForInFlightTakeAndIsRejected() throws Exception {
        CountDownLatch release = hold(() -> shiftSwapService.take(storeId, swapId, b));

        CompletableFuture<?> cancel = CompletableFuture.supplyAsync(() -> shiftSwapService.cancel(storeId, swapId, a));
        assertBlockedThenRelease(cancel, release);

        assertError(cancel, ErrorCode.SWAP_NOT_OPEN);
        assertThat(statusOf(swapId)).isEqualTo("TAKEN");
        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
    }

    @Test
    void takeWaitsForInFlightCancelAndIsRejected() throws Exception {
        CountDownLatch release = hold(() -> shiftSwapService.cancel(storeId, swapId, a));

        CompletableFuture<?> take = CompletableFuture.supplyAsync(() -> shiftSwapService.take(storeId, swapId, b));
        assertBlockedThenRelease(take, release);

        assertError(take, ErrorCode.SWAP_NOT_OPEN);
        assertThat(statusOf(swapId)).isEqualTo("CANCELLED");
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
    }

    // 원래 담당자의 출근이 먼저면 받기는 출근 연결을 보고 W005
    @Test
    void takeWaitsForOriginalClockInAndIsRejected() throws Exception {
        now("2030-01-15T08:30:00");
        CountDownLatch release = hold(() -> attendanceService.clockIn(storeId, a));

        CompletableFuture<?> take = CompletableFuture.supplyAsync(() -> shiftSwapService.take(storeId, swapId, b));
        assertBlockedThenRelease(take, release);

        assertError(take, ErrorCode.SCHEDULE_HAS_ATTENDANCE);
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
    }

    /*
     * 받기가 먼저면 원래 담당자의 출근은 기다렸다가 바뀐 담당자를 보고 대타 근무에 연결하지 않는다.
     * 출근은 REPEATABLE READ지만 직원 행 락 전에 잠금 조회만 하므로 첫 일반 조회(스냅샷 생성)가 락을 얻은 뒤에 일어난다
     */
    @Test
    void originalClockInWaitsForInFlightTakeAndIsUnscheduled() throws Exception {
        now("2030-01-15T08:30:00");
        CountDownLatch release = hold(() -> shiftSwapService.take(storeId, swapId, b));

        CompletableFuture<WorkItemResponse> clockIn =
                CompletableFuture.supplyAsync(() -> attendanceService.clockIn(storeId, a));
        assertBlockedThenRelease(clockIn, release);

        assertThat(clockIn.get(10, TimeUnit.SECONDS).unscheduled()).isTrue();
        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_records WHERE schedule_id = ?", Integer.class, schedule)).isZero();
    }

    // 받는 사람에게 겹치는 일정이 먼저 추가되면 받기는 W003
    @Test
    void takeWaitsForTakersNewScheduleAndIsRejectedAsOverlap() throws Exception {
        CountDownLatch release = hold(() -> scheduleService.create(storeId, new ScheduleCreateRequest(
                memberB, at("2030-01-15T12:00:00"), at("2030-01-15T20:00:00"), 0)));

        CompletableFuture<?> take = CompletableFuture.supplyAsync(() -> shiftSwapService.take(storeId, swapId, b));
        assertBlockedThenRelease(take, release);

        assertError(take, ErrorCode.SCHEDULE_OVERLAP);
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
        assertThat(statusOf(swapId)).isEqualTo("OPEN");
    }

    // 받기가 먼저면 받는 사람에게 겹치는 일정 추가가 W003
    @Test
    void takersNewScheduleWaitsForInFlightTakeAndIsRejectedAsOverlap() throws Exception {
        CountDownLatch release = hold(() -> shiftSwapService.take(storeId, swapId, b));

        CompletableFuture<?> create = CompletableFuture.supplyAsync(() -> scheduleService.create(storeId,
                new ScheduleCreateRequest(memberB, at("2030-01-15T12:00:00"), at("2030-01-15T20:00:00"), 0)));
        assertBlockedThenRelease(create, release);

        assertError(create, ErrorCode.SCHEDULE_OVERLAP);
        assertThat(scheduleCountOf(memberB)).isEqualTo(1);
    }

    // 받기가 먼저면 관리자 일정 수정은 잠근 담당자(A)가 더는 담당자가 아니라 W013
    @Test
    void managerUpdateWaitsForInFlightTakeAndIsRejectedAsChanged() throws Exception {
        CountDownLatch release = hold(() -> shiftSwapService.take(storeId, swapId, b));

        CompletableFuture<?> update = CompletableFuture.supplyAsync(() -> scheduleService.update(storeId, schedule,
                new ScheduleUpdateRequest(at("2030-01-15T10:00:00"), at("2030-01-15T18:00:00"), 0)));
        assertBlockedThenRelease(update, release);

        assertError(update, ErrorCode.SCHEDULE_CHANGED);
        assertThat(assigneeOf(schedule)).isEqualTo(memberB);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT start_at FROM work_schedules WHERE id = ?", LocalDateTime.class, schedule))
                .isEqualTo(at("2030-01-15T09:00:00"));
    }

    // 관리자 수정이 먼저면 열린 요청이 자동 취소되어 받기는 W008
    @Test
    void takeWaitsForInFlightManagerUpdateAndIsRejected() throws Exception {
        CountDownLatch release = hold(() -> scheduleService.update(storeId, schedule,
                new ScheduleUpdateRequest(at("2030-01-15T10:00:00"), at("2030-01-15T18:00:00"), 0)));

        CompletableFuture<?> take = CompletableFuture.supplyAsync(() -> shiftSwapService.take(storeId, swapId, b));
        assertBlockedThenRelease(take, release);

        assertError(take, ErrorCode.SWAP_NOT_OPEN);
        assertThat(assigneeOf(schedule)).isEqualTo(memberA);
        assertThat(statusOf(swapId)).isEqualTo("CANCELLED");
    }

    // 같은 근무를 두 번 올리면 뒤쪽은 담당자 행 락을 기다렸다가 앞의 열린 요청을 보고 W007
    @Test
    void concurrentOpensOnSameShiftCreateOnlyOne() throws Exception {
        Long other = createSchedule(owner, storeId, memberA, "2030-01-16T09:00:00", "2030-01-16T18:00:00");
        CountDownLatch release = hold(() -> shiftSwapService.open(storeId, other, a));

        CompletableFuture<?> second = CompletableFuture.supplyAsync(() -> shiftSwapService.open(storeId, other, owner));
        assertBlockedThenRelease(second, release);

        assertError(second, ErrorCode.SWAP_ALREADY_OPEN);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM shift_swap_requests WHERE schedule_id = ?", Integer.class, other)).isEqualTo(1);
    }

    // 쓰기를 실행하고 커밋하지 않은 채 잡아 둔다. 돌려준 래치를 풀면 커밋한다.
    // 서비스 메서드는 이 트랜잭션에 합류해 자기 격리 설정이 무시되므로, 일정·대타 쓰기와 같은 READ COMMITTED로 연다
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

    private int scheduleCountOf(Long memberId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM work_schedules WHERE store_member_id = ?", Integer.class, memberId);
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
