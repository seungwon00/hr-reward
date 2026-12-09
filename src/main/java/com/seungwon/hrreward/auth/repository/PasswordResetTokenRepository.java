package com.seungwon.hrreward.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

// 비밀번호 재설정 토큰 저장소 (Redis)
//   auth:pwreset:{tokenHash}     = userId     TTL = 30분, GETDEL로 1회용
//   auth:pwreset:user:{userId}   = tokenHash  TTL = 30분, 새 요청 때 이전 토큰을 지우기 위한 포인터
// 두 키 갱신을 Lua로 묶어, 동시에 두 번 요청해도 유효한 토큰이 하나만 남게 한다
@Repository
@RequiredArgsConstructor
public class PasswordResetTokenRepository {

    private static final String TOKEN_KEY_PREFIX = "auth:pwreset:";
    private static final String USER_KEY_PREFIX = "auth:pwreset:user:";

    // KEYS[1] 토큰 키, KEYS[2] 사용자 포인터 키 / ARGV[1] userId, ARGV[2] TTL(ms), ARGV[3] 토큰 키 접두사, ARGV[4] tokenHash
    private static final RedisScript<Long> SAVE = RedisScript.of("""
            local previous = redis.call('GET', KEYS[2])
            if previous then
              redis.call('DEL', ARGV[3] .. previous)
            end
            redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[2])
            redis.call('SET', KEYS[2], ARGV[4], 'PX', ARGV[2])
            return 1
            """, Long.class);

    // KEYS[1] 사용자 포인터 키 / ARGV[1] 토큰 키 접두사
    private static final RedisScript<Long> DELETE_BY_USER = RedisScript.of("""
            local current = redis.call('GET', KEYS[1])
            if current then
              redis.call('DEL', ARGV[1] .. current)
            end
            redis.call('DEL', KEYS[1])
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    // 이 사용자의 이전 토큰은 무효가 된다
    public void save(String tokenHash, Long userId, Duration ttl) {
        redisTemplate.execute(SAVE, List.of(tokenKey(tokenHash), userKey(userId)),
                String.valueOf(userId), String.valueOf(ttl.toMillis()), TOKEN_KEY_PREFIX, tokenHash);
    }

    // GETDEL로 꺼내면서 삭제한다. 같은 토큰으로 동시에 요청해도 한 요청만 userId를 받는다
    public Optional<Long> consume(String tokenHash) {
        return Optional.ofNullable(redisTemplate.opsForValue().getAndDelete(tokenKey(tokenHash)))
                .map(Long::valueOf);
    }

    // 비밀번호를 바꾼 뒤 남은 재설정 토큰을 모두 지운다
    public void deleteByUserId(Long userId) {
        redisTemplate.execute(DELETE_BY_USER, List.of(userKey(userId)), TOKEN_KEY_PREFIX);
    }

    private static String tokenKey(String tokenHash) {
        return TOKEN_KEY_PREFIX + tokenHash;
    }

    private static String userKey(Long userId) {
        return USER_KEY_PREFIX + userId;
    }
}
