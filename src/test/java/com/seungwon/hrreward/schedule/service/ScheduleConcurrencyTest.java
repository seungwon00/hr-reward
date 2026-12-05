package com.seungwon.hrreward.schedule.service;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.service.AttendanceService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.dto.request.ScheduleCreateRequest;
import com.seungwon.hrreward.schedule.dto.request.ScheduleUpdateRequest;
import com.seungwon.hrreward.schedule.dto.response.ScheduleCopyResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 같은 직원에 대한 일정 쓰기끼리, 일정 쓰기와 출근 사이의 동시성 (#32).
 * 겹침은 DB 제약이 없어서 직원 행 락과 READ COMMITTED에 기댄다. 한쪽 트랜잭션을 커밋하지 않고 잡아 둔 채
 * 다른 쪽을 시작해서, 직원 행 락을 기다린 쪽이 먼저 커밋된 일정을 보고 겹침으로 판단하는지 확인한다
 */
class ScheduleConcurrencyTest extends AttendanceApiTestSupport {

    private static final long BLOCKED_CHECK_MILLIS = 500;

    @Autowired
    private ScheduleService scheduleService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AttendanceService attendanceService;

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
        now("2030-01-10T07:00:00");
    }

    @Test
    void overlappingCreatesForSameMemberAreSerialized() throws Exception {
        CountDownLatch release = holdCreate("2030-01-15T09:00:00", "2030-01-15T18:00:00");

        CompletableFuture<?> second = CompletableFuture.supplyAsync(() ->
                scheduleService.create(storeId, createRequest("2030-01-15T10:00:00", "2030-01-15T12:00:00")));
        assertBlockedThenRelease(second, release);

        assertError(second, ErrorCode.SCHEDULE_OVERLAP);
        assertThat(scheduleCount()).isEqualTo(1);
    }

    @Test
    void updateIntoOverlapWaitsAndIsRejected() throws Exception {
        Long other = createSchedule(owner, storeId, memberId, "2030-01-15T19:00:00", "2030-01-15T21:00:00");
        CountDownLatch release = holdCreate("2030-01-15T09:00:00", "2030-01-15T18:00:00");

        CompletableFuture<?> update = CompletableFuture.supplyAsync(() ->
                scheduleService.update(storeId, other, new ScheduleUpdateRequest(
                        at("2030-01-15T10:00:00"), at("2030-01-15T12:00:00"), 0)));
        assertBlockedThenRelease(update, release);

        assertError(update, ErrorCode.SCHEDULE_OVERLAP);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT start_at FROM work_schedules WHERE id = ?", LocalDateTime.class, other))
                .isEqualTo(at("2030-01-15T19:00:00"));
    }

    @Test
    void copyPreviousWeekSkipsScheduleCommittedWhileWaiting() throws Exception {
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00");
        CountDownLatch release = holdCreate("2030-01-14T10:00:00", "2030-01-14T12:00:00");

        CompletableFuture<ScheduleCopyResponse> copy = CompletableFuture.supplyAsync(() ->
                scheduleService.copyPreviousWeek(storeId, LocalDate.parse("2030-01-14")));
        assertBlockedThenRelease(copy, release);

        assertThat(copy.get(10, TimeUnit.SECONDS)).isEqualTo(new ScheduleCopyResponse(0, 1));
        assertThat(scheduleCount()).isEqualTo(2);
    }

    // 출근도 같은 직원 행을 잠근다. 락을 기다리는 동안 출근이 연결되면 수정·삭제는 막혀야 한다
    @Test
    void updateWaitsForInFlightClockInAndIsRejected() throws Exception {
        Long schedule = createSchedule(owner, storeId, memberId, "2030-01-15T09:00:00", "2030-01-15T18:00:00");
        now("2030-01-15T08:30:00");
        CountDownLatch release = holdClockIn();

        CompletableFuture<?> update = CompletableFuture.supplyAsync(() ->
                scheduleService.update(storeId, schedule, new ScheduleUpdateRequest(
                        at("2030-01-15T10:00:00"), at("2030-01-15T18:00:00"), 0)));
        assertBlockedThenRelease(update, release);

        assertError(update, ErrorCode.SCHEDULE_HAS_ATTENDANCE);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT start_at FROM work_schedules WHERE id = ?", LocalDateTime.class, schedule))
                .isEqualTo(at("2030-01-15T09:00:00"));
    }

    @Test
    void deleteWaitsForInFlightClockInAndIsRejected() throws Exception {
        Long schedule = createSchedule(owner, storeId, memberId, "2030-01-15T09:00:00", "2030-01-15T18:00:00");
        now("2030-01-15T08:30:00");
        CountDownLatch release = holdClockIn();

        CompletableFuture<Void> delete = CompletableFuture.runAsync(() -> scheduleService.delete(storeId, schedule));
        assertBlockedThenRelease(delete, release);

        assertError(delete, ErrorCode.SCHEDULE_HAS_ATTENDANCE);
        assertThat(scheduleCount()).isEqualTo(1);
    }

    /*
     * 반대 방향: 일정 수정·삭제가 직원 행 락을 잡고 있는 동안 출근하면, 출근은 기다렸다가 커밋된 일정을 본다.
     * 출근은 직원 행 락 전에 잠금 조회만 하므로, 첫 일반 조회(=REPEATABLE READ 스냅샷 생성)가 락을 얻은 뒤에 일어난다
     */
    @Test
    void clockInWaitsForInFlightScheduleDeleteAndRecordsUnscheduled() throws Exception {
        Long schedule = createSchedule(owner, storeId, memberId, "2030-01-15T09:00:00", "2030-01-15T18:00:00");
        now("2030-01-15T08:30:00");
        CountDownLatch release = hold(() -> scheduleService.delete(storeId, schedule));

        CompletableFuture<WorkItemResponse> clockIn =
                CompletableFuture.supplyAsync(() -> attendanceService.clockIn(storeId, employee));
        assertBlockedThenRelease(clockIn, release);

        WorkItemResponse result = clockIn.get(10, TimeUnit.SECONDS);
        assertThat(result.unscheduled()).isTrue();
        assertThat(scheduleCount()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM attendance_records WHERE schedule_id IS NULL", Integer.class)).isEqualTo(1);
    }

    @Test
    void clockInWaitsForInFlightScheduleUpdateAndJudgesByNewStart() throws Exception {
        Long schedule = createSchedule(owner, storeId, memberId, "2030-01-15T09:00:00", "2030-01-15T18:00:00");
        now("2030-01-15T09:40:00");
        CountDownLatch release = hold(() -> scheduleService.update(storeId, schedule, new ScheduleUpdateRequest(
                at("2030-01-15T10:00:00"), at("2030-01-15T18:00:00"), 0)));

        CompletableFuture<WorkItemResponse> clockIn =
                CompletableFuture.supplyAsync(() -> attendanceService.clockIn(storeId, employee));
        assertBlockedThenRelease(clockIn, release);

        WorkItemResponse result = clockIn.get(10, TimeUnit.SECONDS);
        assertThat(result.scheduleId()).isEqualTo(schedule);
        assertThat(result.scheduledStartAt()).isEqualTo(at("2030-01-15T10:00:00"));
        assertThat(result.late()).isFalse();
    }

    // 일정을 등록하고 커밋하지 않은 채 잡아 둔다. 돌려준 래치를 풀면 커밋한다
    private CountDownLatch holdCreate(String startAt, String endAt) throws InterruptedException {
        return hold(() -> scheduleService.create(storeId, createRequest(startAt, endAt)));
    }

    private CountDownLatch holdClockIn() throws InterruptedException {
        return hold(() -> attendanceService.clockIn(storeId, employee));
    }

    private CountDownLatch hold(Runnable write) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture.runAsync(() ->
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    write.run();
                    done.countDown();
                    await(release);
                }));
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        return release;
    }

    // 상대 트랜잭션이 직원 행 락을 잡고 있는 동안 기다리는지 확인하고, 상대를 커밋시킨다
    private void assertBlockedThenRelease(CompletableFuture<?> waiting, CountDownLatch release)
            throws InterruptedException {
        Thread.sleep(BLOCKED_CHECK_MILLIS);
        assertThat(waiting).isNotDone();
        release.countDown();
    }

    private ScheduleCreateRequest createRequest(String startAt, String endAt) {
        return new ScheduleCreateRequest(memberId, at(startAt), at(endAt), 0);
    }

    private int scheduleCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM work_schedules", Integer.class);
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
