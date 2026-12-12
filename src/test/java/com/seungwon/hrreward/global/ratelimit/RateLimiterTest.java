package com.seungwon.hrreward.global.ratelimit;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RateLimiterTest {

    private static final RateLimitPolicy POLICY = RateLimitPolicy.PASSWORD_RESET_REQUEST_EMAIL; // 3회/1시간

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @AfterEach
    void tearDown() {
        redisTemplate.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
    }

    @Test
    void allowsUpToLimitThenRejectsWithRetryAfter() {
        for (int i = 0; i < POLICY.limit(); i++) {
            rateLimiter.check(POLICY, "user@test.com");
        }

        assertThatThrownBy(() -> rateLimiter.check(POLICY, "user@test.com"))
                .isInstanceOfSatisfying(RateLimitExceededException.class, e ->
                        assertThat(e.getRetryAfterSeconds()).isBetween(3500L, 3600L));
    }

    @Test
    void countsKeysAndPoliciesSeparately() {
        exhaust(POLICY, "user@test.com");

        assertThatCode(() -> rateLimiter.check(POLICY, "other@test.com")).doesNotThrowAnyException();
        assertThatCode(() -> rateLimiter.check(RateLimitPolicy.PASSWORD_RESET_REQUEST_IP, "user@test.com"))
                .doesNotThrowAnyException();
    }

    @Test
    void normalizesCaseAndWhitespace() {
        exhaust(POLICY, "user@test.com");

        assertThatThrownBy(() -> rateLimiter.check(POLICY, "  USER@test.com "))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void storesHashedKeyWithWindowTtl() {
        rateLimiter.check(POLICY, "user@test.com");

        String key = RateLimiter.redisKey(POLICY, "user@test.com");
        assertThat(key).startsWith("rl:password_reset_request_email:").doesNotContain("user@test.com");
        assertThat(redisTemplate.getExpire(key)).isBetween(3590L, 3600L);
    }

    @Test
    void resetsAfterWindowExpires() throws InterruptedException {
        exhaust(POLICY, "user@test.com");
        // 윈도가 끝난 상황을 만든다
        redisTemplate.expire(RateLimiter.redisKey(POLICY, "user@test.com"), Duration.ofMillis(50));
        Thread.sleep(150);

        assertThatCode(() -> rateLimiter.check(POLICY, "user@test.com")).doesNotThrowAnyException();
    }

    @Test
    void skipsBlankKey() {
        for (int i = 0; i < POLICY.limit() + 2; i++) {
            rateLimiter.check(POLICY, null);
        }
    }

    // ---------- 실패만 세기 (beginFailureAttempt) ----------

    private static final RateLimitPolicy FAILURES = RateLimitPolicy.STORE_JOIN_FAILURE_USER; // 10회/1시간

    @Test
    void failureAttemptsAreCountedUntilLimitThenRejectedWithRetryAfter() {
        Limit limit = new Limit(FAILURES, "7");
        for (int i = 0; i < FAILURES.limit(); i++) {
            rateLimiter.beginFailureAttempt(limit); // 실패로 남김
        }

        assertThatThrownBy(() -> rateLimiter.beginFailureAttempt(limit))
                .isInstanceOfSatisfying(RateLimitExceededException.class, e ->
                        assertThat(e.getRetryAfterSeconds()).isBetween(3500L, 3600L));
        // 막힌 시도는 세지 않는다
        assertThat(count(limit)).isEqualTo(FAILURES.limit());
    }

    @Test
    void succeededAndNotCountedAttemptsAreReleased() {
        Limit limit = new Limit(FAILURES, "7");

        for (int i = 0; i < FAILURES.limit() * 3; i++) {
            FailureAttempt attempt = rateLimiter.beginFailureAttempt(limit);
            if (i % 2 == 0) {
                attempt.succeeded();
            } else {
                attempt.notCounted();
            }
        }

        assertThat(count(limit)).isZero();
    }

    @Test
    void succeededResetsOnlyTheGivenLimits() {
        Limit kept = new Limit(RateLimitPolicy.LOGIN_FAILURE_IP, "10.0.0.1");
        Limit reset = new Limit(RateLimitPolicy.LOGIN_FAILURE_EMAIL_IP, "user@test.com|10.0.0.1");
        for (int i = 0; i < 3; i++) {
            rateLimiter.beginFailureAttempt(kept, reset);
        }

        rateLimiter.beginFailureAttempt(kept, reset).succeeded(reset);

        assertThat(count(kept)).isEqualTo(3);
        assertThat(redisTemplate.hasKey(RateLimiter.redisKey(reset.policy(), reset.key()))).isFalse();
    }

    @Test
    void blockedByOneLimitReleasesTheOthers() {
        Limit open = new Limit(RateLimitPolicy.STORE_JOIN_FAILURE_IP, "10.0.0.1");
        Limit full = new Limit(FAILURES, "7");
        for (int i = 0; i < FAILURES.limit(); i++) {
            rateLimiter.beginFailureAttempt(full);
        }

        assertThatThrownBy(() -> rateLimiter.beginFailureAttempt(open, full))
                .isInstanceOf(RateLimitExceededException.class);
        assertThat(count(open)).isZero();
    }

    @Test
    void concurrentAttemptsNeverExceedTheLimit() throws Exception {
        Limit limit = new Limit(FAILURES, "7");
        int threads = 30;
        List<Callable<Boolean>> tasks = Collections.nCopies(threads, () -> {
            try {
                rateLimiter.beginFailureAttempt(limit);
                return true;
            } catch (RateLimitExceededException e) {
                return false;
            }
        });

        long allowed;
        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            allowed = executor.invokeAll(tasks).stream().filter(f -> {
                try {
                    return f.get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).count();
        }

        assertThat(allowed).isEqualTo(FAILURES.limit());
        assertThat(count(limit)).isEqualTo(FAILURES.limit());
    }

    @Test
    void failureAttemptSkipsBlankKey() {
        for (int i = 0; i < FAILURES.limit() + 2; i++) {
            rateLimiter.beginFailureAttempt(new Limit(FAILURES, null), new Limit(FAILURES, " "));
        }
    }

    private int count(Limit limit) {
        String value = redisTemplate.opsForValue().get(RateLimiter.redisKey(limit.policy(), limit.key()));
        return value == null ? 0 : Integer.parseInt(value);
    }

    private void exhaust(RateLimitPolicy policy, String key) {
        for (int i = 0; i < policy.limit(); i++) {
            rateLimiter.check(policy, key);
        }
        assertThatThrownBy(() -> rateLimiter.check(policy, key)).isInstanceOf(RateLimitExceededException.class);
    }
}
