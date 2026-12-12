package com.seungwon.hrreward.user.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.domain.UserStatus;
import com.seungwon.hrreward.user.dto.response.UserMeResponse;
import com.seungwon.hrreward.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    // 없는 이메일로 로그인해도 BCrypt 비교를 한 번 수행해 응답 시간으로 가입 여부가 드러나지 않게 함
    private final String dummyPasswordHash;
    private final Clock clock;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional
    public Long signUp(String email, String rawPassword, String name, String phone) {
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
        }
        try {
            User user = userRepository.saveAndFlush(
                    User.create(email, passwordEncoder.encode(rawPassword), name, phone));
            return user.getId();
        } catch (DataIntegrityViolationException e) {
            // existsByEmail 확인 후 동시에 같은 이메일로 가입한 경우 (uk_users_email 위반)
            throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
        }
    }

    // 탈퇴한 회원은 토큰이 남아 있어도 없는 회원으로 본다
    public UserMeResponse getMe(Long userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .map(UserMeResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    // 인증 코드 발송·확인 대상. 탈퇴 회원은 없는 회원으로 본다
    public User getActive(Long userId) {
        return userRepository.findById(userId)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    public boolean isEmailVerified(Long userId) {
        return getActive(userId).isEmailVerified();
    }

    // 이미 인증됐으면 A005
    @Transactional
    public void verifyEmail(Long userId) {
        getActive(userId).verifyEmail(LocalDateTime.now(clock));
    }

    // 세션 세대 (DB 원본). 없는 사용자면 empty
    public Optional<Long> findSessionGeneration(Long userId) {
        return userRepository.findSessionGeneration(userId);
    }

    // 세션 세대를 올려 새 세대를 반환한다. 호출한 쪽 트랜잭션이 커밋될 때 반영된다
    @Transactional
    public long advanceSessionGeneration(Long userId, long atLeast) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        return user.advanceSessionGeneration(atLeast);
    }

    // 다른 도메인에서 연관관계를 걸 때 사용. 인증된 userId(FK로 존재 보장)에만 사용한다
    public User getReference(Long userId) {
        return userRepository.getReferenceById(userId);
    }

    // 비밀번호 재설정 메일을 보낼 대상. 없는 이메일·탈퇴 회원은 똑같이 empty
    public Optional<User> findActiveByEmail(String email) {
        return userRepository.findByEmail(email)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE);
    }

    // 재설정 토큰으로 확인된 사용자의 비밀번호를 바꾼다. 그 사이 탈퇴했으면 empty.
    // 메일의 링크를 받았다는 건 이메일 소유 증명이므로 미인증이면 인증됨으로 기록한다
    @Transactional
    public Optional<User> resetPassword(Long userId, String rawPassword) {
        return userRepository.findById(userId)
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .map(user -> {
                    user.changePassword(passwordEncoder.encode(rawPassword));
                    if (!user.isEmailVerified()) {
                        user.verifyEmail(LocalDateTime.now(clock));
                    }
                    return user;
                });
    }

    // 이메일 없음, 비밀번호 불일치, 소셜 전용 계정, 탈퇴 회원 모두 같은 에러로 응답한다
    public Long authenticate(String email, String rawPassword) {
        User user = userRepository.findByEmail(email).orElse(null);
        String passwordHash = (user != null && user.getPassword() != null) ? user.getPassword() : dummyPasswordHash;
        boolean matches = passwordEncoder.matches(rawPassword, passwordHash);

        if (user == null || user.getPassword() == null || !matches || user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        return user.getId();
    }
}
