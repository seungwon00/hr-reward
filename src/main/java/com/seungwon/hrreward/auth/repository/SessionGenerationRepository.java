package com.seungwon.hrreward.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

// 세션 세대 캐시 (Redis). 원본은 users.session_generation
//   auth:gen:{userId} = 세대   만료 없음 (사용자당 수십 바이트. 지워지면 DB에서 다시 채운다)
// 캐시 채우기와 올리기가 엇갈려도 값이 뒤로 가지 않게:
//   - 채우기(fillIfAbsent)는 키가 없을 때만 쓴다 (DB에서 읽은 옛 값이 방금 올린 값을 덮지 않게)
//   - 올리기(raiseTo)는 지금 값보다 클 때만 쓴다
@Repository
@RequiredArgsConstructor
public class SessionGenerationRepository {

    public static final String KEY_PREFIX = "auth:gen:";

    // KEYS[1] / ARGV[1] 새 세대
    private static final RedisScript<Long> RAISE_TO = RedisScript.of("""
            local current = tonumber(redis.call('GET', KEYS[1]) or '-1')
            local next = tonumber(ARGV[1])
            if next > current then
              redis.call('SET', KEYS[1], ARGV[1])
              return next
            end
            return current
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    public Optional<Long> find(Long userId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(userId))).map(Long::valueOf);
    }

    public void fillIfAbsent(Long userId, long generation) {
        redisTemplate.opsForValue().setIfAbsent(key(userId), String.valueOf(generation));
    }

    public void raiseTo(Long userId, long generation) {
        redisTemplate.execute(RAISE_TO, List.of(key(userId)), String.valueOf(generation));
    }

    static String key(Long userId) {
        return KEY_PREFIX + userId;
    }
}
