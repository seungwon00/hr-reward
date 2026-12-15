package com.seungwon.hrreward.global.ratelimit;

import com.seungwon.hrreward.global.auth.SecureTokens;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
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

    // 반환: {1 = 세었음 / 0 = 한도 초과(이번 1회는 되돌림), 남은 만료 시간(ms)}
    private static final RedisScript<List> ACQUIRE = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
              ttl = tonumber(ARGV[1])
            end
            if count > tonumber(ARGV[2]) then
              redis.call('DECR', KEYS[1])
              return {0, ttl}
            end
            return {1, ttl}
            """, List.class);

    // 만료 시간은 그대로 두고 1 줄인다. 이미 만료됐거나 0이면 아무것도 하지 않는다
    private static final RedisScript<Long> RELEASE = RedisScript.of("""
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count > 0 then
              redis.call('DECR', KEYS[1])
            end
            return 1
            """, Long.class);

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

    /**
     * 실패만 세는 제한(로그인, 초대 코드 가입)의 시작. 이번 시도를 먼저 실패 1회로 세 두고(한도를 넘으면 되돌린 뒤 429),
     * 결과를 보고 {@link FailureAttempt#succeeded()} 등으로 되돌린다.
     * "검사 → 실패 후 기록" 순서로 하면 동시에 보낸 요청들이 모두 검사를 통과해 한도를 넘길 수 있어서,
     * 세는 것과 한도 검사를 한 번의 Lua 실행으로 묶었다.
     * 여러 기준 중 하나라도 막히면 앞에서 세 둔 기준도 되돌린다. 키가 없으면(null·빈 값) 그 기준은 건너뛴다
     */
    public FailureAttempt beginFailureAttempt(Limit... limits) {
        List<Limit> acquired = new ArrayList<>();
        for (Limit limit : limits) {
            if (limit.key() == null || limit.key().isBlank()) {
                continue;
            }
            List<?> result = redisTemplate.execute(ACQUIRE, List.of(redisKey(limit.policy(), limit.key())),
                    String.valueOf(limit.policy().window().toMillis()), String.valueOf(limit.policy().limit()));
            boolean allowed = ((Number) result.get(0)).longValue() == 1;
            if (!allowed) {
                acquired.forEach(this::release);
                long ttlMillis = ((Number) result.get(1)).longValue();
                throw new RateLimitExceededException(Math.max(1, (ttlMillis + 999) / 1000));
            }
            acquired.add(limit);
        }
        return new FailureAttempt(this, List.copyOf(acquired));
    }

    // 세어 둔 1회를 되돌린다 (0 아래로는 내려가지 않음)
    void release(Limit limit) {
        redisTemplate.execute(RELEASE, List.of(redisKey(limit.policy(), limit.key())));
    }

    // 카운터를 지운다 (로그인 성공 시 이메일+IP 기준 초기화, 잠긴 태블릿을 원장이 풀 때)
    public void reset(Limit limit) {
        redisTemplate.delete(redisKey(limit.policy(), limit.key()));
    }

    /** 제한 기준 하나: 규칙 + 키(이메일·IP·사용자 등) */
    public record Limit(RateLimitPolicy policy, String key) {
    }

    static String redisKey(RateLimitPolicy policy, String key) {
        String normalized = key.trim().toLowerCase(Locale.ROOT);
        return KEY_PREFIX + policy.name().toLowerCase(Locale.ROOT) + ":" + SecureTokens.sha256(normalized);
    }
}
