package com.seungwon.hrreward.global.ratelimit;

import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;

import java.util.List;

/**
 * {@link RateLimiter#beginFailureAttempt}로 시작한 시도. 시작할 때 이미 실패 1회로 세어 두었으므로
 * - 실패(세야 하는 실패): 아무것도 하지 않는다
 * - 성공, 또는 세지 않는 실패: {@link #succeeded()} / {@link #notCounted()}로 되돌린다
 */
public final class FailureAttempt {

    private final RateLimiter rateLimiter;
    private final List<Limit> counted;

    FailureAttempt(RateLimiter rateLimiter, List<Limit> counted) {
        this.rateLimiter = rateLimiter;
        this.counted = counted;
    }

    /** 성공: 세어 둔 1회를 되돌리고, resetOnSuccess 기준은 카운터를 아예 지운다 */
    public void succeeded(Limit... resetOnSuccess) {
        List<Limit> resets = List.of(resetOnSuccess);
        for (Limit limit : counted) {
            if (resets.contains(limit)) {
                rateLimiter.reset(limit);
            } else {
                rateLimiter.release(limit);
            }
        }
    }

    /** 실패지만 세지 않는 경우(예: 만료된 초대 코드, 입력값 오류): 세어 둔 1회만 되돌린다 */
    public void notCounted() {
        counted.forEach(rateLimiter::release);
    }
}
