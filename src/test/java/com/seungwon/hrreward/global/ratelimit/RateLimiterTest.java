package com.seungwon.hrreward.global.ratelimit;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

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

    private void exhaust(RateLimitPolicy policy, String key) {
        for (int i = 0; i < policy.limit(); i++) {
            rateLimiter.check(policy, key);
        }
        assertThatThrownBy(() -> rateLimiter.check(policy, key)).isInstanceOf(RateLimitExceededException.class);
    }
}
