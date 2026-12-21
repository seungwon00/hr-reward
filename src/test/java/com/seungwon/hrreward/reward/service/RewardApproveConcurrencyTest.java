package com.seungwon.hrreward.reward.service;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import com.seungwon.hrreward.closing.service.AttendanceClosingService;
import com.seungwon.hrreward.coupon.dto.request.CouponTemplateRequest;
import com.seungwon.hrreward.coupon.service.CouponTemplateService;
import com.seungwon.hrreward.reward.domain.RewardRuleType;
import com.seungwon.hrreward.reward.dto.request.RewardRuleRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// 같은 달 승인 요청이 동시에 여러 번 와도 쿠폰은 한 번만 지급된다 (매장 행 배타 락 + 대기 후보만 처리)
class RewardApproveConcurrencyTest extends AttendanceApiTestSupport {

    private static final int THREADS = 5;
    private static final YearMonth JANUARY = YearMonth.of(2030, 1);

    @Autowired
    private RewardService rewardService;

    @Autowired
    private RewardRuleService ruleService;

    @Autowired
    private CouponTemplateService templateService;

    @Autowired
    private AttendanceClosingService closingService;

    @Test
    void concurrentApprovalsIssueOnce() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        List<Long> employees = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Long employee = createUser();
            Long memberId = addActiveEmployee(storeId, owner, employee);
            createSchedule(owner, storeId, memberId, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
            employees.add(employee);
        }
        now("2030-01-07T08:55:00");
        for (Long employee : employees) {
            clockInOk(employee, storeId);
        }
        now("2030-01-07T18:00:00");
        for (Long employee : employees) {
            clockOut(employee, storeId);
        }
        Long templateId = templateService.create(storeId, owner, new CouponTemplateRequest("음료 1잔 무료", null, 7, null))
                .templateId();
        ruleService.create(storeId, owner, new RewardRuleRequest(RewardRuleType.PERFECT_ATTENDANCE, "개근 보상",
                1, null, null, templateId, 2));
        now("2030-02-01T07:00:00");
        closingService.close(storeId, owner, JANUARY);

        List<Throwable> errors = new ArrayList<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        for (int i = 0; i < THREADS; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    rewardService.approve(storeId, owner, JANUARY);
                } catch (Throwable e) {
                    synchronized (errors) {
                        errors.add(e);
                    }
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        assertThat(errors).isEmpty();
        // 3명 × 2장, 한 번만
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM coupons", Integer.class)).isEqualTo(6);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM reward_candidates WHERE status = 'APPROVED'", Integer.class)).isEqualTo(3);
    }
}
