package com.seungwon.hrreward.user.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Locale;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20)
    private AccountType accountType;

    // 학생 계정(CHILD)만. 누가 만들었는지에 따라 관리 주체가 다르다
    @Enumerated(EnumType.STRING)
    @Column(name = "child_origin", length = 20)
    private ChildOrigin childOrigin;

    // 일반 계정(STANDARD)만
    @Column(name = "email", unique = true, length = 255)
    private String email;

    // 학생 계정(CHILD)만. 소문자로 저장한다
    @Column(name = "login_id", unique = true, length = 20)
    private String loginId;

    // 소셜 로그인 전용 계정은 null
    @Column(name = "password", length = 255)
    private String password;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    // 일반 계정(STANDARD)만
    @Column(name = "phone", length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    // null이면 이메일 미인증
    @Column(name = "email_verified_at")
    private LocalDateTime emailVerifiedAt;

    // 세션 세대. 올리면 이전 세대로 발급된 리프레시·액세스 토큰이 모두 무효가 된다 (SessionService)
    @Column(name = "session_generation", nullable = false)
    private long sessionGeneration;

    private User(AccountType accountType, ChildOrigin childOrigin, String email, String loginId, String password,
                 String name, String phone) {
        this.accountType = accountType;
        this.childOrigin = childOrigin;
        this.email = email;
        this.loginId = loginId;
        this.password = password;
        this.name = name;
        this.phone = phone;
        this.status = UserStatus.ACTIVE;
    }

    public static User create(String email, String encodedPassword, String name, String phone) {
        return new User(AccountType.STANDARD, null, email, null, encodedPassword, name, phone);
    }

    /** 학생 계정. 이메일·전화 없이 로그인 ID로 로그인한다 (설계 academy.md 3.7) */
    public static User createChild(String loginId, String encodedPassword, String name, ChildOrigin origin) {
        return new User(AccountType.CHILD, origin, null, loginId.toLowerCase(Locale.ROOT), encodedPassword, name, null);
    }

    public boolean isChild() {
        return accountType == AccountType.CHILD;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    // 학생 계정은 이메일이 없어 인증될 수 없다 (인증되면 ROLE_VERIFIED로 모든 API가 열린다)
    public void verifyEmail(LocalDateTime now) {
        if (isChild()) {
            throw new BusinessException(ErrorCode.CHILD_ACCOUNT_RESTRICTED);
        }
        if (isEmailVerified()) {
            throw new BusinessException(ErrorCode.EMAIL_ALREADY_VERIFIED);
        }
        this.emailVerifiedAt = now;
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    /**
     * 모든 세션을 끝낸다: 세대를 현재 값과 atLeast 중 큰 값보다 1 올리고 새 세대를 반환한다.
     * atLeast는 Redis에 캐시된 세대다. 커밋에 실패해 캐시가 DB보다 앞서 있었더라도 새 세대가 그보다 커야
     * 그사이 캐시 세대로 발급된 토큰까지 무효가 된다
     */
    public long advanceSessionGeneration(long atLeast) {
        this.sessionGeneration = Math.max(sessionGeneration, atLeast) + 1;
        return sessionGeneration;
    }

    public void withdraw() {
        if (status == UserStatus.WITHDRAWN) {
            throw new BusinessException(ErrorCode.USER_ALREADY_WITHDRAWN);
        }
        this.status = UserStatus.WITHDRAWN;
    }
}
