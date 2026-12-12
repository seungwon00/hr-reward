package com.seungwon.hrreward.global.ratelimit;

import java.time.Duration;

// 요청 횟수 제한 규칙. 이름에 기준(이메일·IP·사용자)을 넣고, 한 요청에 여러 규칙을 함께 검사한다.
// 새 기능(예: 초대 코드 가입 신청 #12)은 여기에 규칙을 추가하고 RateLimiter.check를 부르면 된다
public enum RateLimitPolicy {

    PASSWORD_RESET_REQUEST_EMAIL(3, Duration.ofHours(1)),
    PASSWORD_RESET_REQUEST_IP(20, Duration.ofHours(1)),
    PASSWORD_RESET_CONFIRM_IP(20, Duration.ofHours(1)),
    // 인증 코드 발송: 사용자당 60초에 1번 + 1시간에 5번 (윈도가 둘이라 규칙을 나눔). 가입 때 보낸 첫 코드도 센다
    EMAIL_CODE_SEND_USER_COOLDOWN(1, Duration.ofSeconds(60)),
    EMAIL_CODE_SEND_USER(5, Duration.ofHours(1)),
    EMAIL_CODE_SEND_IP(20, Duration.ofHours(1)),
    EMAIL_CODE_VERIFY_USER(10, Duration.ofHours(1)),
    EMAIL_CODE_VERIFY_IP(50, Duration.ofHours(1)),
    // 가입도 임의 주소로 메일(인증 코드)을 보내므로 IP별로 제한한다
    SIGN_UP_IP(10, Duration.ofHours(1));

    private final int limit;
    private final Duration window;

    RateLimitPolicy(int limit, Duration window) {
        this.limit = limit;
        this.window = window;
    }

    public int limit() {
        return limit;
    }

    public Duration window() {
        return window;
    }
}
