package com.seungwon.hrreward.studentaccount.domain;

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

import java.time.LocalDateTime;

/**
 * 보호자가 만든 학생 계정(GUARDIAN)의 법정대리인 동의 기록 (설계 2.3). 삽입만 한다: 누가·언제·어떤 문안으로.
 * 계정을 지워도 증빙으로 남고, 학생을 파기할 때 함께 지운다. 관리 권한은 이 행이 아니라 지금의 보호자 연결로 본다
 */
@Getter
@Entity
@Table(name = "child_account_guardians")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChildAccountGuardian {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "child_user_id", nullable = false, updatable = false)
    private User childUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "guardian_user_id", nullable = false, updatable = false)
    private User guardianUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "consent_version", nullable = false, length = 20, updatable = false)
    private String consentVersion;

    @Column(name = "agreed_at", nullable = false, updatable = false)
    private LocalDateTime agreedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private ChildAccountGuardian(User childUser, User guardianUser, Student student, String consentVersion,
                                 LocalDateTime agreedAt) {
        this.childUser = childUser;
        this.guardianUser = guardianUser;
        this.student = student;
        this.consentVersion = consentVersion;
        this.agreedAt = agreedAt;
    }

    public static ChildAccountGuardian agree(User childUser, User guardianUser, Student student,
                                             String consentVersion, LocalDateTime now) {
        return new ChildAccountGuardian(childUser, guardianUser, student, consentVersion, now);
    }
}
