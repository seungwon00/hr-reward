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
    SIGN_UP_IP(10, Duration.ofHours(1)),

    // 아래는 실패만 센다 (RateLimiter.beginFailureAttempt). 수치를 정한 이유는 feat/rate-limit-auth PR 본문 참고
    // 로그인: IP별(공유 와이파이 고려해 넉넉히) / 이메일+IP(본인 오타 여유, 성공 시 초기화) /
    // 이메일별(여러 IP로 나눈 공격의 상한. 남이 일부러 틀려 주인을 잠그는 것을 어렵게 넉넉히)
    LOGIN_FAILURE_IP(50, Duration.ofMinutes(15)),
    LOGIN_FAILURE_EMAIL_IP(10, Duration.ofMinutes(15)),
    LOGIN_FAILURE_EMAIL(100, Duration.ofHours(1)),
    // 초대 코드 가입 신청: 없는 코드(I004)만 센다
    STORE_JOIN_FAILURE_USER(10, Duration.ofHours(1)),
    STORE_JOIN_FAILURE_IP(30, Duration.ofHours(1)),
    // 학원 태블릿 PIN: 맞는 학생이 없는 입력만 단말별로 센다 (설계 7.1). 하루 한도를 넘으면 단말을 잠근다(DB)
    KIOSK_PIN_FAILURE_DEVICE_SHORT(5, Duration.ofMinutes(1)),
    KIOSK_PIN_FAILURE_DEVICE(20, Duration.ofHours(1)),
    KIOSK_PIN_FAILURE_DEVICE_DAY(50, Duration.ofHours(24)),
    // 태블릿 페어링: 틀린 코드만 IP별로 센다 (인증 전 공개 경로)
    KIOSK_PAIR_FAILURE_IP(10, Duration.ofHours(1)),
    // 보호자 연결 코드: 맞지 않는 코드(G001)만 사용자별·IP별로 센다 (설계 7.3)
    GUARDIAN_LINK_FAILURE_USER(10, Duration.ofHours(1)),
    GUARDIAN_LINK_FAILURE_IP(30, Duration.ofHours(1)),
    // 학생 본인 가입(공개 경로): 맞지 않는 학생 연결 코드(L001)만 IP별로 센다
    STUDENT_ACCOUNT_SIGNUP_FAILURE_IP(10, Duration.ofHours(1)),
    // 로그인 ID 중복(L003)으로 남의 ID를 알아내는 것을 막는 제한. 코드 실패와 따로 센다.
    // 가입은 맞는 코드를 가진 사람만 닿으므로 코드+IP별, 보호자 생성은 보호자별
    STUDENT_ACCOUNT_SIGNUP_LOGIN_ID_TAKEN_CODE_IP(20, Duration.ofHours(1)),
    STUDENT_ACCOUNT_CREATE_LOGIN_ID_TAKEN_USER(20, Duration.ofHours(1)),
    // 학생 본인 비밀번호 변경·계정 삭제: 현재 비밀번호가 틀린 것(L008)만 사용자별로 센다 (빼앗긴 세션으로 비밀번호 대입 방지)
    STUDENT_SELF_PASSWORD_FAILURE_USER(10, Duration.ofHours(1));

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
