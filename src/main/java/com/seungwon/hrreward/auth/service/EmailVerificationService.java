package com.seungwon.hrreward.auth.service;

import com.seungwon.hrreward.auth.repository.EmailVerificationCodeRepository;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.mail.MailDispatcher;
import com.seungwon.hrreward.global.mail.MailTemplates;
import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EmailVerificationService {

    static final Duration CODE_VALIDITY = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 5;

    private final UserService userService;
    private final EmailVerificationCodeRepository codeRepository;
    private final VerificationCodeHasher codeHasher;
    private final RateLimiter rateLimiter;
    private final MailDispatcher mailDispatcher;

    // 가입 직후 첫 코드. 가입 트랜잭션 안에서 불리고, 메일은 커밋된 뒤에만 나간다 (가입이 롤백되면 안 나감)
    public void sendForNewUser(Long userId, String email, String name) {
        countSend(userId);
        issue(userId, email, name);
    }

    // 재발송: 새 코드로 덮어써 이전 코드는 무효가 된다
    public void resend(Long userId, String clientIp) {
        User user = userService.getActive(userId);
        // 학생 계정은 이메일이 없다. 필터(ROLE_CHILD)가 막지만 메일이 null 주소로 나가지 않게 한 번 더
        if (user.isChild()) {
            throw new BusinessException(ErrorCode.CHILD_ACCOUNT_RESTRICTED);
        }
        if (user.isEmailVerified()) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_VERIFIED);
        }
        rateLimiter.check(RateLimitPolicy.EMAIL_CODE_SEND_IP, clientIp);
        countSend(userId);
        issue(userId, user.getEmail(), user.getName());
    }

    // 일치하면 인증됨으로 기록. 불일치 A006, 만료·시도 횟수 소진 A007 (5번째 오답부터 A007)
    @Transactional
    public void verify(Long userId, String code, String clientIp) {
        rateLimiter.check(RateLimitPolicy.EMAIL_CODE_VERIFY_IP, clientIp);
        rateLimiter.check(RateLimitPolicy.EMAIL_CODE_VERIFY_USER, String.valueOf(userId));
        userService.requireStandard(userId);
        if (userService.isEmailVerified(userId)) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_VERIFIED);
        }
        switch (codeRepository.verify(userId, codeHasher.hash(userId, code), MAX_ATTEMPTS)) {
            case MATCHED -> userService.verifyEmail(userId);
            case MISMATCHED -> throw new BusinessException(ErrorCode.VERIFICATION_CODE_MISMATCH);
            case EXPIRED -> throw new BusinessException(ErrorCode.VERIFICATION_CODE_EXPIRED);
        }
    }

    private void countSend(Long userId) {
        String key = String.valueOf(userId);
        rateLimiter.check(RateLimitPolicy.EMAIL_CODE_SEND_USER_COOLDOWN, key);
        rateLimiter.check(RateLimitPolicy.EMAIL_CODE_SEND_USER, key);
    }

    private void issue(Long userId, String email, String name) {
        String code = VerificationCodeHasher.generateCode();
        codeRepository.save(userId, codeHasher.hash(userId, code), CODE_VALIDITY);
        mailDispatcher.send(MailTemplates.verificationCode(email, name, code, CODE_VALIDITY.toMinutes()));
    }
}
