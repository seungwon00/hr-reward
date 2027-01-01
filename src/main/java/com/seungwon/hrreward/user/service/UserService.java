package com.seungwon.hrreward.user.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.domain.UserStatus;
import com.seungwon.hrreward.user.dto.response.UserMeResponse;
import com.seungwon.hrreward.user.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    // 없는 이메일로 로그인해도 BCrypt 비교를 한 번 수행해 응답 시간으로 가입 여부가 드러나지 않게 함
    private final String dummyPasswordHash;
    private final Clock clock;

    private static final String LOGIN_ID_UNIQUE = "uk_users_login_id";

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

    /**
     * 학생 계정을 만든다 (학생 기록과의 연결·동의 기록은 부르는 쪽이). 로그인 ID는 정규화된 값.
     * 같은 로그인 ID가 있으면 L003 (동시에 같은 ID로 만든 경우는 uk_users_login_id가 막는다)
     */
    @Transactional
    public User createStudentAccount(String loginId, String rawPassword, String name, ChildOrigin origin) {
        if (userRepository.existsByLoginId(loginId)) {
            throw new BusinessException(ErrorCode.LOGIN_ID_DUPLICATED);
        }
        try {
            return userRepository.saveAndFlush(
                    User.createChild(loginId, passwordEncoder.encode(rawPassword), name, origin));
        } catch (DataIntegrityViolationException e) {
            // 확인 뒤 같은 로그인 ID로 동시에 만든 경우만 L003. 다른 제약 위반은 원인을 숨기지 않고 그대로
            if (LOGIN_ID_UNIQUE.equals(constraintName(e))) {
                throw new BusinessException(ErrorCode.LOGIN_ID_DUPLICATED);
            }
            throw e;
        }
    }

    // Hibernate가 뽑은 제약 이름. MySQL은 "테이블.제약" 꼴로 올 수 있어 마지막 부분만, 대소문자 무시
    private static String constraintName(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve && cve.getConstraintName() != null) {
                String name = cve.getConstraintName();
                return name.substring(name.lastIndexOf('.') + 1).replace("`", "").toLowerCase(Locale.ROOT);
            }
        }
        return null;
    }

    /** 학생 계정 비밀번호를 바꾼다 (보호자·원장 재설정). 세션 종료는 부르는 쪽이 한다 */
    @Transactional
    public void resetStudentPassword(Long userId, String rawPassword) {
        getStudentAccount(userId).changePassword(passwordEncoder.encode(rawPassword));
    }

    @Transactional
    public void suspendStudentAccount(Long userId) {
        getStudentAccount(userId).suspend();
    }

    @Transactional
    public void resumeStudentAccount(Long userId) {
        getStudentAccount(userId).resume();
    }

    /** 학생 계정 삭제(익명화). 세션 종료는 부르는 쪽이 한다 */
    @Transactional
    public void anonymizeStudentAccount(Long userId) {
        getStudentAccount(userId).anonymizeStudentAccount();
    }

    /** 학생 본인 확인 (비밀번호 변경·계정 삭제): 지금 비밀번호가 맞나 */
    public boolean matchesStudentPassword(Long userId, String rawPassword) {
        String hash = getStudentAccount(userId).getPassword();
        return hash != null && passwordEncoder.matches(rawPassword, hash);
    }

    private User getStudentAccount(Long userId) {
        return userRepository.findById(userId)
                .filter(User::isChild)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_ACCOUNT_NOT_FOUND));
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

    /**
     * 학생 계정(CHILD)이면 거부한다. 필터(ROLE_CHILD)가 이미 막지만, 학생 계정이 가지면 안 되는 관계(매장 소속·보호자 연결)를
     * 만드는 서비스 진입점에서 한 번 더 확인한다. 없는 사용자는 여기서 판단하지 않는다 (호출한 쪽 규칙대로)
     */
    public void requireStandard(Long userId) {
        userRepository.findById(userId)
                .filter(User::isChild)
                .ifPresent(user -> {
                    throw new BusinessException(ErrorCode.CHILD_ACCOUNT_RESTRICTED);
                });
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
                    // 재설정 링크는 이메일로만 가므로 학생 계정은 닿을 수 없다. 닿더라도 인증됨으로 기록하지 않게 막는다
                    if (user.isChild()) {
                        throw new BusinessException(ErrorCode.CHILD_ACCOUNT_RESTRICTED);
                    }
                    user.changePassword(passwordEncoder.encode(rawPassword));
                    if (!user.isEmailVerified()) {
                        user.verifyEmail(LocalDateTime.now(clock));
                    }
                    return user;
                });
    }

    /**
     * 식별자에 @가 있으면 이메일, 없으면 학생 계정의 로그인 ID로 찾는다 (로그인 ID에는 @를 쓸 수 없다).
     * 식별자는 호출한 쪽(AuthService)이 정규화(trim·소문자)해서 준다.
     * 없는 계정, 비밀번호 불일치, 소셜 전용 계정, 탈퇴·정지 회원 모두 같은 에러로 응답한다
     */
    public Long authenticate(String identifier, String rawPassword) {
        User user = (identifier.contains("@")
                ? userRepository.findByEmail(identifier)
                : userRepository.findByLoginId(identifier)).orElse(null);
        String passwordHash = (user != null && user.getPassword() != null) ? user.getPassword() : dummyPasswordHash;
        boolean matches = passwordEncoder.matches(rawPassword, passwordHash);

        if (user == null || user.getPassword() == null || !matches || user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }
        return user.getId();
    }
}
