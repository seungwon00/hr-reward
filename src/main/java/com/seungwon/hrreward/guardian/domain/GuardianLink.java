package com.seungwon.hrreward.guardian.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

import java.time.LocalDateTime;

/**
 * 보호자(학부모 계정)와 학생의 연결. 학부모는 store_members가 아니라 이 연결로만 자녀 정보를 본다 (설계 4.3).
 * 해제는 행을 지우지 않고 REVOKED로 남긴다 (누가·언제 끊었는지). 다시 연결하면 새 행
 */
@Getter
@Entity
@Table(name = "guardian_links")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuardianLink extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private GuardianLinkStatus status;

    @Column(name = "linked_at", nullable = false, updatable = false)
    private LocalDateTime linkedAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revoke_source", length = 20)
    private GuardianLinkRevokeSource revokeSource;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revoked_by")
    private User revokedBy;

    // 앱 안 알림: 이 시각 뒤의 일이 안 읽음
    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    // 같은 학생·보호자의 활성 연결 1개 제약용 생성 컬럼 (DB가 계산)
    @Column(name = "active_key", length = 41, insertable = false, updatable = false)
    private String activeKey;

    private GuardianLink(Student student, User user, LocalDateTime now) {
        this.student = student;
        this.user = user;
        this.status = GuardianLinkStatus.ACTIVE;
        this.linkedAt = now;
    }

    public static GuardianLink link(Student student, User user, LocalDateTime now) {
        return new GuardianLink(student, user, now);
    }

    /** 보호자가 스스로 연결을 끊는다 */
    public void revokeByGuardian(LocalDateTime now) {
        revoke(GuardianLinkRevokeSource.GUARDIAN, null, now);
    }

    /** 원장·실장이 모르는 연결 등을 끊는다 */
    public void revokeByAcademy(User manager, LocalDateTime now) {
        revoke(GuardianLinkRevokeSource.ACADEMY, manager, now);
    }

    /** 피드를 여기까지 읽었다 */
    public void markSeen(LocalDateTime now) {
        requireActive();
        this.lastSeenAt = now;
    }

    /** 안 읽음 기준 시각: 마지막으로 본 때, 본 적 없으면 연결한 때 (연결 전 일은 읽은 것으로 본다) */
    public LocalDateTime seenUntil() {
        return lastSeenAt != null ? lastSeenAt : linkedAt;
    }

    public boolean isActive() {
        return status == GuardianLinkStatus.ACTIVE;
    }

    private void revoke(GuardianLinkRevokeSource source, User manager, LocalDateTime now) {
        requireActive();
        this.status = GuardianLinkStatus.REVOKED;
        this.revokeSource = source;
        this.revokedBy = manager;
        this.revokedAt = now;
    }

    private void requireActive() {
        if (!isActive()) {
            throw new BusinessException(ErrorCode.GUARDIAN_LINK_NOT_FOUND);
        }
    }
}
