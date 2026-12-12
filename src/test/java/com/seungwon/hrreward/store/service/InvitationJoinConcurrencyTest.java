package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.StoreApiTestSupport;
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

// 비관적 락으로 usedCount가 maxUses를 넘지 않는지 실제 동시 요청으로 검증
class InvitationJoinConcurrencyTest extends StoreApiTestSupport {

    private static final int MAX_USES = 5;
    private static final int THREADS = 20;

    @Autowired
    private StoreMemberService storeMemberService;

    @Test
    void concurrentJoinsNeverExceedMaxUses() throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner, "{\"maxUses\":" + MAX_USES + "}");
        List<Long> applicants = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            applicants.add(createUser());
        }

        AtomicInteger success = new AtomicInteger();
        Map<ErrorCode, AtomicInteger> failures = new ConcurrentHashMap<>();
        List<Throwable> unexpected = new ArrayList<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        for (Long userId : applicants) {
            pool.submit(() -> {
                try {
                    start.await();
                    storeMemberService.join(userId, code, null);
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
        assertThat(success.get()).isEqualTo(MAX_USES);
        assertThat(failures).containsOnlyKeys(ErrorCode.INVITATION_EXHAUSTED);
        assertThat(failures.get(ErrorCode.INVITATION_EXHAUSTED).get()).isEqualTo(THREADS - MAX_USES);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT used_count FROM store_invitations WHERE code = ?", Integer.class, code)).isEqualTo(MAX_USES);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM store_members WHERE store_id = ? AND status = 'PENDING'", Integer.class, storeId))
                .isEqualTo(MAX_USES);
    }
}
