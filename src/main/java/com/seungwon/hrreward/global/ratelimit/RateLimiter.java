package com.seungwon.hrreward.global.ratelimit;

import com.seungwon.hrreward.global.auth.SecureTokens;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

// Redis 고정 윈도 카운터.
//   rl:{policy}:{sha256(key)} = 요청 수   TTL = 윈도 길이 (첫 요청 때 설정)
// 키에는 이메일·IP 원문 대신 해시를 넣는다. INCR와 만료 설정을 Lua로 묶어 만료 없는 키가 남지 않게 한다
@Component
@RequiredArgsConstructor
public class RateLimiter {

    private static final String KEY_PREFIX = "rl:";

    // 반환: {현재 요청 수, 남은 만료 시간(ms)}
    private static final RedisScript<List> INCREMENT = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
              ttl = tonumber(ARGV[1])
            end
            return {count, ttl}
            """, List.class);

    private final StringRedisTemplate redisTemplate;

    // 한도를 넘으면 RateLimitExceededException. 키가 없으면(null·빈 값) 검사하지 않는다
    public void check(RateLimitPolicy policy, String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        List<?> result = redisTemplate.execute(INCREMENT, List.of(redisKey(policy, key)),
                String.valueOf(policy.window().toMillis()));
        long count = ((Number) result.get(0)).longValue();
        long ttlMillis = ((Number) result.get(1)).longValue();
        if (count > policy.limit()) {
            throw new RateLimitExceededException(Math.max(1, (ttlMillis + 999) / 1000));
        }
    }

    static String redisKey(RateLimitPolicy policy, String key) {
        String normalized = key.trim().toLowerCase(Locale.ROOT);
        return KEY_PREFIX + policy.name().toLowerCase(Locale.ROOT) + ":" + SecureTokens.sha256(normalized);
    }
}
