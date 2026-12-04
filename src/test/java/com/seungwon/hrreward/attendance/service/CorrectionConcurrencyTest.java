package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.CorrectionApiTestSupport;
import com.seungwon.hrreward.attendance.domain.CorrectionDraft;
import com.seungwon.hrreward.attendance.dto.response.CorrectionResultResponse;
import com.seungwon.hrreward.closing.dto.response.ClosingMonthResponse;
import com.seungwon.hrreward.closing.service.AttendanceClosingService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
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

/**
 * 수정과 마감, 같은 직원에 대한 수정끼리의 동시성.
 * 한쪽 트랜잭션을 커밋하지 않고 잡아 둔 채 다른 쪽을 시작해서, 기다렸다가 커밋된 결과를 보고 판단하는지 확인한다
 */
class CorrectionConcurrencyTest extends CorrectionApiTestSupport {

    private static final YearMonth JANUARY = YearMonth.of(2030, 1);
    private static final long BLOCKED_CHECK_MILLIS = 500;

    @Autowired
    private AttendanceCorrectionService correctionService;

    @Autowired
    private AttendanceClosingService closingService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long record;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        Long memberId = addActiveEmployee(storeId, owner, employee);
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        record = punch(employee, storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00");
        now("2030-02-05T12:00:00");
    }

    @Test
    void closingWaitsForInFlightRequestAndIsBlockedByIt() throws Exception {
        setCorrectionMode(owner, storeId, "APPROVAL");
        CountDownLatch requested = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> correctionTx = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    assertThat(correctionService.correct(storeId, employee, record, draft("2030-01-07T09:00:00"))
                            .result()).isEqualTo(CorrectionResultResponse.Result.PENDING);
                    requested.countDown();
                    await(release);
                }));
        assertThat(requested.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<ClosingMonthResponse> closing =
                CompletableFuture.supplyAsync(() -> closingService.close(storeId, owner, JANUARY));
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(closing).isNotDone();

        release.countDown();
        correctionTx.get(10, TimeUnit.SECONDS);
        assertError(closing, ErrorCode.CLOSING_HAS_PENDING_CORRECTIONS);
    }

    @Test
    void correctionWaitsForInFlightClosingAndIsRejected() throws Exception {
        CountDownLatch closed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> closingTx = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    closingService.close(storeId, owner, JANUARY);
                    closed.countDown();
                    await(release);
                }));
        assertThat(closed.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<CorrectionResultResponse> correction = CompletableFuture.supplyAsync(() ->
                correctionService.correct(storeId, owner, record, draft("2030-01-07T09:00:00")));
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(correction).isNotDone();

        release.countDown();
        closingTx.get(10, TimeUnit.SECONDS);
        assertError(correction, ErrorCode.ATTENDANCE_PERIOD_CLOSED);
        // 마감 스냅샷은 고치기 전 시각 기준(지각 1회) 그대로다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT late_count FROM attendance_closing_summaries", Integer.class)).isEqualTo(1);
    }

    /**
     * 같은 직원이 겹치는 기록을 동시에 추가하면 하나만 된다. 겹침은 DB 제약이 없어서 직원 행 락과
     * READ COMMITTED에 기댄다: 락을 기다린 쪽이 먼저 커밋된 기록을 보고 409를 낸다
     */
    @Test
    void overlappingAddsForSameMemberAreSerialized() throws Exception {
        CountDownLatch added = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> first = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    correctionService.add(storeId, employee, null, null, new CorrectionDraft(
                            at("2030-02-01T10:00:00"), at("2030-02-01T12:00:00"), null, null));
                    added.countDown();
                    await(release);
                }));
        assertThat(added.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<CorrectionResultResponse> second = CompletableFuture.supplyAsync(() ->
                correctionService.add(storeId, employee, null, null, new CorrectionDraft(
                        at("2030-02-01T11:00:00"), at("2030-02-01T13:00:00"), null, null)));
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(second).isNotDone();

        release.countDown();
        first.get(10, TimeUnit.SECONDS);
        assertError(second, ErrorCode.CORRECTION_OVERLAP);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_records WHERE source = 'MANUAL'", Integer.class)).isEqualTo(1);
    }

    @Test
    void concurrentRequestsForSameRecordLeaveOnePending() throws Exception {
        setCorrectionMode(owner, storeId, "APPROVAL");
        CountDownLatch requested = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Void> first = CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    correctionService.correct(storeId, employee, record, draft("2030-01-07T09:00:00"));
                    requested.countDown();
                    await(release);
                }));
        assertThat(requested.await(10, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<CorrectionResultResponse> second = CompletableFuture.supplyAsync(() ->
                correctionService.correct(storeId, employee, record, draft("2030-01-07T09:01:00")));
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(second).isNotDone();

        release.countDown();
        first.get(10, TimeUnit.SECONDS);
        assertError(second, ErrorCode.CORRECTION_PENDING_EXISTS);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_correction_requests WHERE status = 'PENDING'", Integer.class))
                .isEqualTo(1);
    }

    private static CorrectionDraft draft(String clockIn) {
        return new CorrectionDraft(at(clockIn), at("2030-01-07T18:00:00"), null, null);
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
