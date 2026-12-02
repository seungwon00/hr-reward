package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

// 같은 직원이 동시에 출근을 여러 번 눌러도 열린 기록은 하나만 생긴다
class ClockInConcurrencyTest extends AttendanceApiTestSupport {

    private static final int THREADS = 10;

    @Autowired
    private AttendanceService attendanceService;

    @Test
    void concurrentClockInsCreateOneRecord() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        Long employee = createUser();
        Long memberId = addActiveEmployee(storeId, owner, employee);
        createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
        now("2030-01-07T08:55:00");

        AtomicInteger success = new AtomicInteger();
        Map<ErrorCode, AtomicInteger> failures = new ConcurrentHashMap<>();
        List<Throwable> unexpected = new ArrayList<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        for (int i = 0; i < THREADS; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    attendanceService.clockIn(storeId, employee);
                    success.incrementAndGet();
                } catch (BusinessException e) {
                    failures.computeIfAbsent(e.getErrorCode(), k -> new AtomicInteger()).incrementAndGet();
                } catch (Throwable e) {
                    synchronized (unexpected) {
                        unexpected.add(e);
                    }
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        assertThat(unexpected).isEmpty();
        assertThat(success.get()).isEqualTo(1);
        assertThat(failures).containsOnlyKeys(ErrorCode.ALREADY_CLOCKED_IN);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM attendance_records", Integer.class)).isEqualTo(1);
    }
}
