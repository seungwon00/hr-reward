package com.seungwon.hrreward.guardian.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 원장·실장이 발급하는 보호자 연결 코드 (설계 3.6·7.3). 해시만 저장, 7일, 1회용.
 * 학생당 미사용(쓰지도 폐기하지도 않은) 코드는 1개(생성 컬럼 UNIQUE) — 새로 발급하면 이전 코드를 폐기한다
 */
@Getter
@Entity
@Table(name = "student_link_codes")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentLinkCode {

    public static final Duration VALIDITY = Duration.ofDays(7);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "code_hash", nullable = false, length = 64, updatable = false)
    private String codeHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private LocalDateTime expiresAt;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "used_by")
    private User usedBy;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    // 학생당 미사용 코드 1개 제약용 생성 컬럼 (DB가 계산)
    @Column(name = "open_student_id", insertable = false, updatable = false)
    private Long openStudentId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private StudentLinkCode(Student student, String normalizedCode, User createdBy, LocalDateTime now) {
        this.student = student;
        this.codeHash = LinkCode.hash(normalizedCode);
        this.createdBy = createdBy;
        this.expiresAt = now.plus(VALIDITY);
    }

    /** @param normalizedCode {@link LinkCode#random()}로 만든 원문 (저장하지 않는다) */
    public static StudentLinkCode issue(Student student, String normalizedCode, User createdBy, LocalDateTime now) {
        return new StudentLinkCode(student, normalizedCode, createdBy, now);
    }

    /** 쓰지도 폐기하지도 않았고 만료 전 */
    public boolean isUsable(LocalDateTime now) {
        return usedAt == null && revokedAt == null && now.isBefore(expiresAt);
    }

    /** 쓰지도 폐기하지도 않았다 (만료 여부와 상관없이 학생당 1개 자리를 차지한다) */
    public boolean isOpen() {
        return usedAt == null && revokedAt == null;
    }

    /** 보호자가 이 코드로 연결했다. 다시 쓸 수 없다 */
    public void use(User guardian, LocalDateTime now) {
        if (!isUsable(now)) {
            throw new BusinessException(ErrorCode.LINK_CODE_INVALID);
        }
        this.usedAt = now;
        this.usedBy = guardian;
    }

    public void revoke(LocalDateTime now) {
        if (isOpen()) {
            this.revokedAt = now;
        }
    }
}
