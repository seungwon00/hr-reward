package com.seungwon.hrreward.auth.service;

import com.seungwon.hrreward.auth.repository.PasswordResetTokenRepository;
import com.seungwon.hrreward.auth.repository.RefreshTokenRepository;
import com.seungwon.hrreward.global.async.BackgroundTaskRunner;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.mail.MailDispatcher;
import com.seungwon.hrreward.global.mail.MailProperties;
import com.seungwon.hrreward.global.mail.MailTemplates;
import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PasswordResetService {

    static final Duration TOKEN_VALIDITY = Duration.ofMinutes(30);

    private final UserService userService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RateLimiter rateLimiter;
    private final MailDispatcher mailDispatcher;
    private final MailProperties mailProperties;
    private final BackgroundTaskRunner backgroundTaskRunner;

    // 계정이 있든 없든 같은 결과로 끝난다. 요청 횟수 검사만 여기서 하고,
    // 사용자 조회·토큰 저장·메일 발송은 모두 별도 스레드로 넘겨 응답 시간으로도 가입 여부가 드러나지 않게 한다
    public void requestReset(String email, String clientIp) {
        rateLimiter.check(RateLimitPolicy.PASSWORD_RESET_REQUEST_IP, clientIp);
        rateLimiter.check(RateLimitPolicy.PASSWORD_RESET_REQUEST_EMAIL, email);
        backgroundTaskRunner.run("password reset request", () -> issueToken(email));
    }

    // 토큰을 먼저 꺼내(1회용) 사용자를 확정하고, 비밀번호 변경과 전체 로그아웃을 한다.
    // 리프레시 토큰은 커밋 전에 지운다: 커밋이 실패해도 결과는 "로그아웃만 됨"으로 안전한 쪽이다
    @Transactional
    public void confirmReset(String token, String newPassword, String clientIp) {
        rateLimiter.check(RateLimitPolicy.PASSWORD_RESET_CONFIRM_IP, clientIp);
        Long userId = passwordResetTokenRepository.consume(SecureTokens.sha256(token))
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_TOKEN));
        User user = userService.resetPassword(userId, newPassword)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_RESET_TOKEN));

        passwordResetTokenRepository.deleteByUserId(userId);
        refreshTokenRepository.deleteAllByUserId(userId);
        mailDispatcher.send(MailTemplates.passwordChanged(user.getEmail(), user.getName()));
    }

    private void issueToken(String email) {
        User user = userService.findActiveByEmail(email).orElse(null);
        if (user == null) {
            return;
        }
        String token = SecureTokens.generate();
        passwordResetTokenRepository.save(SecureTokens.sha256(token), user.getId(), TOKEN_VALIDITY);
        // 토큰은 #프래그먼트로 넣는다: 브라우저가 서버로 보내지 않아 접근 로그·Referer에 남지 않는다
        String resetUrl = mailProperties.webBaseUrl() + "/reset-password#token=" + token;
        mailDispatcher.send(MailTemplates.passwordReset(user.getEmail(), user.getName(), resetUrl,
                TOKEN_VALIDITY.toMinutes()));
    }
}
