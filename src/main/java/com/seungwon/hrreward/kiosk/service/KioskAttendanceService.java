package com.seungwon.hrreward.kiosk.service;

import com.seungwon.hrreward.global.auth.KioskPrincipal;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.ratelimit.FailureAttempt;
import com.seungwon.hrreward.global.ratelimit.RateLimitExceededException;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.kiosk.dto.response.KioskConfirmResponse;
import com.seungwon.hrreward.kiosk.dto.response.KioskLookupResponse;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.VisitAction;
import com.seungwon.hrreward.studentattendance.dto.response.VisitResultResponse;
import com.seungwon.hrreward.studentattendance.service.StudentVisitService;
import com.seungwon.hrreward.studentpoint.service.StudentPointService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * 태블릿 PIN 등원·하원 (설계 academy.md 5.1·7.1): PIN 조회 → "김민준 등원할까요?" → 맞아요(확정) / 아니에요(취소).
 * <ul>
 *   <li>확인 번호는 Redis에 30초, 1회용(GETDEL). 같은 번호로 두 번 확정해도 기록은 1건</li>
 *   <li>PIN 실패(맞는 학생 없음·정지된 학생)는 이유 없이 D005이고 단말별로 센다 (1분 5회·1시간 20회 → 429, 하루 50회 → 단말 잠금 423)</li>
 *   <li>"아니에요"가 학생 한 명에게 10분 안에 3번이면 그 학생 PIN을 10분 정지한다
 *       (남의 PIN을 알아낸 뒤 이름을 보고 거절하며 다른 학생을 찾는 것을 막는다)</li>
 * </ul>
 * Redis와 여러 서비스를 잇는 조율만 해서 클래스에 트랜잭션을 두지 않는다 (쓰기는 StudentVisitService가 트랜잭션으로)
 */
@Service
@RequiredArgsConstructor
public class KioskAttendanceService {

    static final Duration CONFIRM_TTL = Duration.ofSeconds(30);
    static final int DENY_LIMIT = 3;
    static final Duration DENY_WINDOW = Duration.ofMinutes(10);
    static final Duration SUSPENSION = Duration.ofMinutes(10);

    private static final String CONFIRM_KEY = "kiosk:confirm:";
    private static final String DENY_KEY = "kiosk:deny:";
    private static final String SUSPEND_KEY = "kiosk:suspend:";

    private final StringRedisTemplate redisTemplate;
    private final RateLimiter rateLimiter;
    private final KioskDeviceService deviceService;
    private final StudentService studentService;
    private final StudentVisitService visitService;
    private final StudentPointService pointService;

    public KioskLookupResponse lookup(KioskPrincipal device, String pin) {
        FailureAttempt daily;
        try {
            daily = rateLimiter.beginFailureAttempt(KioskPinLimits.day(device.deviceId()));
        } catch (RateLimitExceededException e) {
            deviceService.lock(device.deviceId());
            throw new BusinessException(ErrorCode.KIOSK_DEVICE_LOCKED);
        }
        FailureAttempt burst;
        try {
            burst = rateLimiter.beginFailureAttempt(KioskPinLimits.burst(device.deviceId()));
        } catch (RateLimitExceededException e) {
            daily.notCounted();
            throw e;
        }

        Optional<Student> found = studentService.findActiveByPin(device.storeId(), pin)
                .filter(s -> !isSuspended(s.getId()));
        if (found.isEmpty()) {
            throw new BusinessException(ErrorCode.KIOSK_PIN_NOT_MATCHED);
        }
        daily.succeeded();
        burst.succeeded();

        Student student = found.get();
        VisitAction action = visitService.nextAction(student.getId());
        String confirmId = SecureTokens.generate();
        redisTemplate.opsForValue().set(CONFIRM_KEY + SecureTokens.sha256(confirmId),
                new Pending(device.deviceId(), student.getId(), action).encode(), CONFIRM_TTL);
        return new KioskLookupResponse(confirmId, student.getName(), action, (int) CONFIRM_TTL.toSeconds());
    }

    /** 등원·하원을 기록하고(그날 첫 출석이면 같은 트랜잭션에서 포인트 적립), 결과 화면용 포인트를 붙인다 */
    public KioskConfirmResponse confirm(KioskPrincipal device, String confirmId) {
        Pending pending = take(device, confirmId);
        int balanceBefore = pointService.balanceOf(device.storeId(), pending.studentId());
        VisitResultResponse result = visitService.confirmAtKiosk(device.storeId(), device.deviceId(),
                pending.studentId(), pending.action());
        return new KioskConfirmResponse(result.studentName(), result.action(), result.at(),
                pointService.kioskPoints(device.storeId(), pending.studentId(), balanceBefore));
    }

    /** "아니에요": 기록하지 않고 그 학생 거절 횟수를 센다 */
    public void cancel(KioskPrincipal device, String confirmId) {
        Pending pending = take(device, confirmId);
        String denyKey = DENY_KEY + pending.studentId();
        Long denials = redisTemplate.opsForValue().increment(denyKey);
        if (denials != null && denials == 1) {
            redisTemplate.expire(denyKey, DENY_WINDOW);
        }
        if (denials != null && denials >= DENY_LIMIT) {
            redisTemplate.opsForValue().set(SUSPEND_KEY + pending.studentId(), "1", SUSPENSION);
            redisTemplate.delete(denyKey);
        }
    }

    private boolean isSuspended(Long studentId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(SUSPEND_KEY + studentId));
    }

    // 1회용: 꺼내면서 지운다. 없거나(30초 지남·이미 씀) 다른 태블릿의 번호면 D006
    private Pending take(KioskPrincipal device, String confirmId) {
        String value = redisTemplate.opsForValue().getAndDelete(CONFIRM_KEY + SecureTokens.sha256(confirmId));
        Pending pending = value == null ? null : Pending.decode(value);
        if (pending == null || !pending.deviceId().equals(device.deviceId())) {
            throw new BusinessException(ErrorCode.KIOSK_CONFIRM_EXPIRED);
        }
        return pending;
    }

    private record Pending(Long deviceId, Long studentId, VisitAction action) {

        String encode() {
            return deviceId + ":" + studentId + ":" + action.name();
        }

        static Pending decode(String value) {
            String[] parts = value.split(":");
            return new Pending(Long.valueOf(parts[0]), Long.valueOf(parts[1]), VisitAction.valueOf(parts[2]));
        }
    }
}
