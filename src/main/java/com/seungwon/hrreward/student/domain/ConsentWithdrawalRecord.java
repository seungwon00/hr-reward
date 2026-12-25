package com.seungwon.hrreward.student.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * 익명 철회 기록 (설계 8.4, 결정 19·23). 철회한 학생을 파기하기 직전에 그 학생의 마지막 철회 기록에서 옮겨 남긴다.
 * 학원 id·방식·문안 버전·시각만 — 학생·보호자를 알아볼 수 있는 값은 두지 않는다. 삽입만 한다
 */
@Getter
@Entity
@Table(name = "consent_withdrawal_records")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ConsentWithdrawalRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false, updatable = false)
    private Long storeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20, updatable = false)
    private ConsentMethod method;

    @Column(name = "form_version", nullable = false, length = 20, updatable = false)
    private String formVersion;

    @Column(name = "withdrawn_at", nullable = false, updatable = false)
    private LocalDateTime withdrawnAt;

    @Column(name = "purged_at", nullable = false, updatable = false)
    private LocalDateTime purgedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private ConsentWithdrawalRecord(Long storeId, ConsentMethod method, String formVersion,
                                    LocalDateTime withdrawnAt, LocalDateTime purgedAt) {
        this.storeId = storeId;
        this.method = method;
        this.formVersion = formVersion;
        this.withdrawnAt = withdrawnAt;
        this.purgedAt = purgedAt;
    }

    /** 철회 기록(WITHDRAW)에서 식별정보를 뺀 값만 옮긴다 */
    public static ConsentWithdrawalRecord of(StudentConsent withdrawal, Long storeId, LocalDateTime purgedAt) {
        if (withdrawal.getKind() != ConsentKind.WITHDRAW) {
            throw new IllegalArgumentException("철회 기록만 옮길 수 있다");
        }
        return new ConsentWithdrawalRecord(storeId, withdrawal.getMethod(), withdrawal.getConsentVersion(),
                withdrawal.getOccurredAt(), purgedAt);
    }
}
