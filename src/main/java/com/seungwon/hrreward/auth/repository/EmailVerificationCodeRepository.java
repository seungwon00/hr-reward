package com.seungwon.hrreward.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;

// 이메일 인증 코드 저장소 (Redis)
//   auth:email-verify:{userId} = Hash { codeHash, attempts }   TTL = 10분
// 재발송하면 새 코드로 덮어쓰고 시도 횟수도 0으로 (이전 코드 자동 무효).
// 확인은 Lua로 비교·시도 횟수 증가·삭제를 한 번에 처리해, 동시에 들어온 오답 요청도 횟수를 건너뛰지 못하게 한다
@Repository
@RequiredArgsConstructor
public class EmailVerificationCodeRepository {

    private static final String KEY_PREFIX = "auth:email-verify:";

    public enum Result {
        MATCHED,    // 일치 → 키 삭제
        MISMATCHED, // 불일치, 아직 시도 가능
        EXPIRED     // 키 없음(만료·사용됨) 또는 이번 오답으로 시도 횟수를 다 씀 → 키 삭제
    }

    // KEYS[1] / ARGV[1] codeHash, ARGV[2] TTL(ms)
    private static final RedisScript<Long> SAVE = RedisScript.of("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'codeHash', ARGV[1], 'attempts', 0)
            redis.call('PEXPIRE', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    // KEYS[1] / ARGV[1] 입력 코드의 해시, ARGV[2] 최대 시도 횟수
    // 반환: 0 = 키 없음, 1 = 일치, 2 = 불일치, 3 = 불일치이고 시도 횟수 소진
    // 비교는 길이와 관계없이 끝까지 XOR로 누적해 일치하는 앞부분 길이가 시간으로 드러나지 않게 한다
    private static final RedisScript<Long> VERIFY = RedisScript.of("""
            local stored = redis.call('HGET', KEYS[1], 'codeHash')
            if not stored then
              return 0
            end
            local given = ARGV[1]
            local diff = 0
            if #stored ~= #given then
              diff = 1
            end
            for i = 1, #stored do
              diff = bit.bor(diff, bit.bxor(string.byte(stored, i), string.byte(given, i) or 0))
            end
            if diff == 0 then
              redis.call('DEL', KEYS[1])
              return 1
            end
            local attempts = redis.call('HINCRBY', KEYS[1], 'attempts', 1)
            if attempts >= tonumber(ARGV[2]) then
              redis.call('DEL', KEYS[1])
              return 3
            end
            return 2
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    public void save(Long userId, String codeHash, Duration ttl) {
        redisTemplate.execute(SAVE, List.of(key(userId)), codeHash, String.valueOf(ttl.toMillis()));
    }

    public Result verify(Long userId, String codeHash, int maxAttempts) {
        Long result = redisTemplate.execute(VERIFY, List.of(key(userId)), codeHash, String.valueOf(maxAttempts));
        return switch (result.intValue()) {
            case 1 -> Result.MATCHED;
            case 2 -> Result.MISMATCHED;
            default -> Result.EXPIRED;
        };
    }

    private static String key(Long userId) {
        return KEY_PREFIX + userId;
    }
}
