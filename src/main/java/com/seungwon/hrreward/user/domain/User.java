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

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = 255)
    private String email;

    // 소셜 로그인 전용 계정은 null
    @Column(name = "password", length = 255)
    private String password;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "phone", nullable = false, length = 20)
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

    private User(String email, String password, String name, String phone) {
        this.email = email;
        this.password = password;
        this.name = name;
        this.phone = phone;
        this.status = UserStatus.ACTIVE;
    }

    public static User create(String email, String encodedPassword, String name, String phone) {
        return new User(email, encodedPassword, name, phone);
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    public void verifyEmail(LocalDateTime now) {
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
