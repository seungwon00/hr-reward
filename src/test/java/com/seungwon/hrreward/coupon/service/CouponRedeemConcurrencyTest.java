package com.seungwon.hrreward.coupon.service;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import com.seungwon.hrreward.coupon.dto.request.CouponIssueRequest;
import com.seungwon.hrreward.coupon.dto.request.CouponTemplateRequest;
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

// 관리자 여러 명이 같은 쿠폰을 동시에 사용 처리해도 한 번만 성공한다 (쿠폰 행 비관적 락)
class CouponRedeemConcurrencyTest extends AttendanceApiTestSupport {

    private static final int THREADS = 10;

    @Autowired
    private CouponService couponService;

    @Autowired
    private CouponTemplateService templateService;

    @Test
    void concurrentRedemptionsSucceedOnce() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        Long employeeMemberId = addActiveEmployee(storeId, owner, createUser());
        List<Long> managers = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            Long manager = createUser();
            addActiveManager(storeId, owner, manager);
            managers.add(manager);
        }
        now("2030-12-03T15:00:00");
        Long templateId = templateService.create(storeId, owner, new CouponTemplateRequest("음료 1잔 무료", null, 7, null))
                .templateId();
        String code = couponService.issue(storeId, owner,
                new CouponIssueRequest(templateId, List.of(employeeMemberId), "칭찬", null)).getFirst().code();

        AtomicInteger success = new AtomicInteger();
        Map<ErrorCode, AtomicInteger> failures = new ConcurrentHashMap<>();
        List<Throwable> unexpected = new ArrayList<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        for (Long manager : managers) {
            pool.submit(() -> {
                try {
                    start.await();
                    couponService.redeem(storeId, manager, code);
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
        assertThat(failures).containsOnlyKeys(ErrorCode.COUPON_ALREADY_USED);
        assertThat(failures.get(ErrorCode.COUPON_ALREADY_USED).get()).isEqualTo(THREADS - 1);
    }
}
