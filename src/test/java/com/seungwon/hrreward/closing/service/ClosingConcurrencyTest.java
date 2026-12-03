package com.seungwon.hrreward.closing.service;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import com.seungwon.hrreward.closing.dto.response.ClosingMonthResponse;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.dto.request.ScheduleCreateRequest;
import com.seungwon.hrreward.schedule.service.ScheduleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 매장 행 S/X 락: 마감과 같은 매장의 일정 변경은 서로 끝날 때까지 기다린다
class ClosingConcurrencyTest extends AttendanceApiTestSupport {

    private static final YearMonth JANUARY = YearMonth.of(2030, 1);
    private static final long BLOCKED_CHECK_MILLIS = 500;

    @Autowired
    private AttendanceClosingService closingService;

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long owner;
    private Long storeId;
    private Long memberId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        memberId = addActiveEmployee(storeId, owner, createUser());
        now("2030-02-01T07:00:00");
    }

    @Test
    void closingWaitsForInFlightScheduleChangeAndIncludesIt() throws Exception {
        CountDownLatch created = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> scheduleTx = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    scheduleService.create(storeId, januarySchedule());
                    created.countDown();
                    await(release);
                }));
        assertThat(created.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<ClosingMonthResponse> closing =
                CompletableFuture.supplyAsync(() -> closingService.close(storeId, owner, JANUARY));
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(closing).isNotDone();

        release.countDown();
        scheduleTx.get(10, TimeUnit.SECONDS);
        ClosingMonthResponse result = closing.get(10, TimeUnit.SECONDS);
        assertThat(result.summaries()).hasSize(1);
        assertThat(result.summaries().getFirst().scheduleCount()).isEqualTo(1);
    }

    @Test
    void scheduleChangeWaitsForInFlightClosingAndIsRejected() throws Exception {
        CountDownLatch closed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> closingTx = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    closingService.close(storeId, owner, JANUARY);
                    closed.countDown();
                    await(release);
                }));
        assertThat(closed.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<Void> scheduleTx =
                CompletableFuture.runAsync(() -> scheduleService.create(storeId, januarySchedule()));
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(scheduleTx).isNotDone();

        release.countDown();
        closingTx.get(10, TimeUnit.SECONDS);
        assertThatThrownBy(() -> scheduleTx.get(10, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ATTENDANCE_PERIOD_CLOSED);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM work_schedules", Integer.class)).isZero();
    }

    private ScheduleCreateRequest januarySchedule() {
        return new ScheduleCreateRequest(memberId, LocalDateTime.parse("2030-01-15T09:00:00"),
                LocalDateTime.parse("2030-01-15T18:00:00"), 60);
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
