package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * 보호자 동의·철회 기록. 삽입만 한다 (누가·언제·어떤 문안으로 동의했는지의 증거)
 */
@Getter
@Entity
@Table(name = "student_consents")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20, updatable = false)
    private ConsentKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20, updatable = false)
    private ConsentMethod method;

    @Column(name = "consent_version", nullable = false, length = 20, updatable = false)
    private String consentVersion;

    @Column(name = "guardian_name", length = 50, updatable = false)
    private String guardianName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "guardian_user_id", updatable = false)
    private User guardianUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recorded_by", updatable = false)
    private User recordedBy;

    @Column(name = "evidence_note", length = 200, updatable = false)
    private String evidenceNote;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private StudentConsent(Student student, ConsentKind kind, String guardianName, User recordedBy,
                           String evidenceNote, LocalDateTime occurredAt) {
        this.student = student;
        this.kind = kind;
        this.method = ConsentMethod.PAPER;
        this.consentVersion = ConsentForm.CURRENT_VERSION;
        this.guardianName = guardianName.strip();
        this.recordedBy = recordedBy;
        this.evidenceNote = evidenceNote == null || evidenceNote.isBlank() ? null : evidenceNote.strip();
        this.occurredAt = occurredAt;
    }

    // 학부모가 앱에서 직접 (이메일 인증된 계정·시각·지금 문안 버전이 증거)
    private StudentConsent(Student student, ConsentKind kind, User guardianUser, LocalDateTime occurredAt) {
        this.student = student;
        this.kind = kind;
        this.method = ConsentMethod.APP;
        this.consentVersion = ConsentForm.CURRENT_VERSION;
        this.guardianUser = guardianUser;
        this.occurredAt = occurredAt;
    }

    // 연결된 학부모가 앱에서 동의서를 읽고 동의 (서면 동의의 보강, 설계 8.2)
    public static StudentConsent appGrant(Student student, User guardianUser, LocalDateTime now) {
        return new StudentConsent(student, ConsentKind.GRANT, guardianUser, now);
    }

    // 연결된 학부모가 앱에서 철회
    public static StudentConsent appWithdraw(Student student, User guardianUser, LocalDateTime now) {
        return new StudentConsent(student, ConsentKind.WITHDRAW, guardianUser, now);
    }

    /** 동의·철회한 보호자 이름: 서면이면 적힌 이름, 앱이면 계정 이름 */
    public String guardianDisplayName() {
        return guardianName != null ? guardianName : guardianUser == null ? null : guardianUser.getName();
    }

    // 원장·실장이 보호자의 서면 동의를 받았다고 기록
    public static StudentConsent paperGrant(Student student, String guardianName, User recordedBy,
                                            String evidenceNote, LocalDateTime now) {
        return new StudentConsent(student, ConsentKind.GRANT, guardianName, recordedBy, evidenceNote, now);
    }

    // 보호자가 철회를 요청했다고 원장·실장이 기록
    public static StudentConsent paperWithdraw(Student student, String guardianName, User recordedBy,
                                               String evidenceNote, LocalDateTime now) {
        return new StudentConsent(student, ConsentKind.WITHDRAW, guardianName, recordedBy, evidenceNote, now);
    }
}
