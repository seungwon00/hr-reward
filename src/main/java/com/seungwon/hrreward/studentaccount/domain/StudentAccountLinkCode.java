package com.seungwon.hrreward.studentaccount.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.guardian.domain.LinkCode;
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
 * 학생 연결 코드: 만 14세 이상 학생이 이 코드로 자기 학생 계정(SELF)을 만든다 (결정 8).
 * 보호자 연결 코드와 같은 형식·규칙(해시만 저장, 7일, 1회용, 학생당 미사용 1개)에 발급한 원장의 14세 확인 시각을 더한다
 */
@Getter
@Entity
@Table(name = "student_account_link_codes")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentAccountLinkCode {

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

    // 발급하며 학생이 만 14세 이상이라고 확인한 원장·실장
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    @Column(name = "age_confirmed_at", nullable = false, updatable = false)
    private LocalDateTime ageConfirmedAt;

    // 학생당 미사용 코드 1개 제약용 생성 컬럼 (DB가 계산)
    @Column(name = "open_student_id", insertable = false, updatable = false)
    private Long openStudentId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private StudentAccountLinkCode(Student student, String normalizedCode, User createdBy, LocalDateTime now) {
        this.student = student;
        this.codeHash = LinkCode.hash(normalizedCode);
        this.createdBy = createdBy;
        this.ageConfirmedAt = now;
        this.expiresAt = now.plus(VALIDITY);
    }

    /** @param normalizedCode {@link LinkCode#random()}로 만든 원문 (저장하지 않는다) */
    public static StudentAccountLinkCode issue(Student student, String normalizedCode, User ageConfirmedBy,
                                               LocalDateTime now) {
        return new StudentAccountLinkCode(student, normalizedCode, ageConfirmedBy, now);
    }

    /** 쓰지도 폐기하지도 않았고 만료 전 */
    public boolean isUsable(LocalDateTime now) {
        return usedAt == null && revokedAt == null && now.isBefore(expiresAt);
    }

    /** 쓰지도 폐기하지도 않았다 (만료 여부와 상관없이 학생당 1개 자리를 차지한다) */
    public boolean isOpen() {
        return usedAt == null && revokedAt == null;
    }

    /** 학생이 이 코드로 계정을 만들었다. 다시 쓸 수 없다 */
    public void use(User account, LocalDateTime now) {
        if (!isUsable(now)) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_CODE_INVALID);
        }
        this.usedAt = now;
        this.usedBy = account;
    }

    public void revoke(LocalDateTime now) {
        if (isOpen()) {
            this.revokedAt = now;
        }
    }
}
