package com.seungwon.hrreward.auth.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

// Refresh Token 저장소 (Redis)
//   auth:refresh:{tokenHash} = "userId:세대:유지"  TTL = refresh 만료 (유지: 1 로그인 유지 / 0 아님, 이슈 #13)
//                              예전 값 "userId"(세대 0), "userId:세대"는 유지 0으로 읽는다
//   auth:user:{userId}       = Set{tokenHash}     TTL = 들어 있는 토큰 중 가장 늦은 만료 이상 (줄이지 않는다)
// 사용자별 Set은 비밀번호 변경·탈퇴 시 전체 기기 로그아웃용. 만료된 토큰 해시가 Set에 남을 수 있지만
// 전체 로그아웃 때 없는 키를 DEL하는 것은 무해하고, Set 자체도 마지막 토큰과 함께 만료된다.
@Repository
@RequiredArgsConstructor
public class RefreshTokenRepository {

    private static final String TOKEN_KEY_PREFIX = "auth:refresh:";
    private static final String USER_KEY_PREFIX = "auth:user:";

    // 새 토큰 저장. 사용자 Set의 TTL은 늘리기만 한다: 1일짜리 세션 토큰이 14일짜리 토큰이 든 Set을 먼저 만료시키지 않게
    // KEYS[1] 토큰 키, KEYS[2] 사용자 Set / ARGV[1] 값, ARGV[2] TTL(ms), ARGV[3] 토큰 해시
    private static final RedisScript<Long> SAVE = RedisScript.of("""
            redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[2])
            redis.call('SADD', KEYS[2], ARGV[3])
            if redis.call('PTTL', KEYS[2]) < tonumber(ARGV[2]) then
              redis.call('PEXPIRE', KEYS[2], ARGV[2])
            end
            return 1
            """, Long.class);

    // 사용자 Set에 든 토큰 키를 모두 지우고 Set도 지운다. 도중에 새 토큰이 끼어들지 않게 Lua로 한 번에 처리
    private static final RedisScript<Long> DELETE_ALL_BY_USER = RedisScript.of("""
            local hashes = redis.call('SMEMBERS', KEYS[1])
            for _, hash in ipairs(hashes) do
              redis.call('DEL', ARGV[1] .. hash)
            end
            redis.call('DEL', KEYS[1])
            return #hashes
            """, Long.class);

    /**
     * 재발급: 기존 토큰 소비 → 세대 확인 → 새 토큰 저장을 한 번에 (이슈 #39).
     * 소비와 저장 사이에 전체 로그아웃(세대 올림 + 삭제)이 끼어들 틈이 없다.
     * 기존 토큰의 세대가 현재 세대(auth:gen)와 다르거나 현재 세대 키가 없으면 새 토큰을 만들지 않는다
     * (호출 전에 SessionService.current로 키를 채워 두므로 키가 없는 경우는 그사이 지워졌을 때뿐 → 안전하게 거부).
     * "로그인 유지" 여부는 기존 토큰 값을 그대로 새 토큰에 옮기고, TTL도 그에 맞춘다.
     * KEYS[1] 기존 토큰 키 / ARGV[1] 토큰 키 접두사, ARGV[2] 사용자 Set 접두사, ARGV[3] 세대 키 접두사,
     * ARGV[4] 새 토큰 해시, ARGV[5] 로그인 유지 TTL(ms), ARGV[6] 기존 토큰 해시, ARGV[7] 세션 TTL(ms)
     * 반환: {"1", userId, 세대, 유지} 성공 / {"0"} 없거나 이미 쓴 토큰 / {"-1"} 세대가 맞지 않음
     */
    private static final RedisScript<List> ROTATE = RedisScript.of("""
            local value = redis.call('GETDEL', KEYS[1])
            if not value then
              return {'0'}
            end
            local parts = {}
            for part in string.gmatch(value, '[^:]+') do
              parts[#parts + 1] = part
            end
            local userId = parts[1]
            local tokenGeneration = parts[2] or '0'
            local persistent = parts[3] or '0'
            local userKey = ARGV[2] .. userId
            redis.call('SREM', userKey, ARGV[6])
            local current = redis.call('GET', ARGV[3] .. userId)
            if (not current) or current ~= tokenGeneration then
              return {'-1'}
            end
            local ttl = ARGV[7]
            if persistent == '1' then
              ttl = ARGV[5]
            end
            redis.call('SET', ARGV[1] .. ARGV[4], userId .. ':' .. current .. ':' .. persistent, 'PX', ttl)
            redis.call('SADD', userKey, ARGV[4])
            if redis.call('PTTL', userKey) < tonumber(ttl) then
              redis.call('PEXPIRE', userKey, ttl)
            end
            return {'1', userId, current, persistent}
            """, List.class);

    private final StringRedisTemplate redisTemplate;

    /** 재발급 결과. 성공이면 새 토큰의 사용자·세대·로그인 유지 여부 */
    public record Rotation(boolean rotated, Long userId, long generation, boolean persistent) {
        static final Rotation REJECTED = new Rotation(false, null, 0, false);
    }

    public void save(String tokenHash, Long userId, long generation, boolean persistent, Duration ttl) {
        redisTemplate.execute(SAVE, List.of(tokenKey(tokenHash), userKey(userId)),
                userId + ":" + generation + ":" + (persistent ? "1" : "0"), String.valueOf(ttl.toMillis()), tokenHash);
    }

    // 같은 토큰으로 동시에 요청해도 GETDEL이라 한 요청만 성공한다
    public Rotation rotate(String oldTokenHash, String newTokenHash, Duration persistentTtl, Duration sessionTtl) {
        List<?> result = redisTemplate.execute(ROTATE, List.of(tokenKey(oldTokenHash)),
                TOKEN_KEY_PREFIX, USER_KEY_PREFIX, SessionGenerationRepository.KEY_PREFIX,
                newTokenHash, String.valueOf(persistentTtl.toMillis()), oldTokenHash, String.valueOf(sessionTtl.toMillis()));
        if (!"1".equals(String.valueOf(result.getFirst()))) {
            return Rotation.REJECTED;
        }
        return new Rotation(true, Long.valueOf(String.valueOf(result.get(1))), Long.parseLong(String.valueOf(result.get(2))),
                "1".equals(String.valueOf(result.get(3))));
    }

    // 토큰을 소비하지 않고 주인만 확인한다 (로그아웃, 재발급 전 세대 캐시 채우기)
    public Optional<Long> findUserId(String tokenHash) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(tokenKey(tokenHash)))
                .map(value -> Long.valueOf(value.split(":", 2)[0]));
    }

    public void delete(String tokenHash, Long userId) {
        redisTemplate.execute(new SessionCallback<>() {
            @Override
            @SuppressWarnings("unchecked")
            public Object execute(RedisOperations operations) throws DataAccessException {
                operations.multi();
                operations.delete(tokenKey(tokenHash));
                operations.opsForSet().remove(userKey(userId), tokenHash);
                return operations.exec();
            }
        });
    }

    // 전체 기기 로그아웃 (비밀번호 변경 등)
    public void deleteAllByUserId(Long userId) {
        redisTemplate.execute(DELETE_ALL_BY_USER, List.of(userKey(userId)), TOKEN_KEY_PREFIX);
    }

    private static String tokenKey(String tokenHash) {
        return TOKEN_KEY_PREFIX + tokenHash;
    }

    private static String userKey(Long userId) {
        return USER_KEY_PREFIX + userId;
    }
}
