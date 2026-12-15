package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 학원 학생. 앱 계정 없이 태블릿 PIN으로 출석한다 (출석은 후속 PR).
 * 최소 정보(이름·학년)만 둔다. PIN은 HMAC만 저장하고 ACTIVE일 때만 있다 — 비활성이 되면 비워서 번호를 풀어 준다
 */
@Getter
@Entity
@Table(name = "students")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Student extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "grade", nullable = false, length = 10)
    private Grade grade;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StudentStatus status;

    @Column(name = "pin_hmac", length = 64)
    private String pinHmac;

    @Column(name = "pin_key_version")
    private Integer pinKeyVersion;

    @Column(name = "pin_issued_at")
    private LocalDateTime pinIssuedAt;

    // 포인트 원장 합계 캐시. 원장 행을 넣을 때 학생 행 락 안에서 함께 바꾼다 (음수일 수 있다: 적립 취소)
    @Column(name = "point_balance", nullable = false)
    private int pointBalance;

    @Column(name = "left_at")
    private LocalDateTime leftAt;

    // 이 날짜가 지나면 개인정보를 파기한다 (파기 배치는 후속 PR)
    @Column(name = "purge_after")
    private LocalDate purgeAfter;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    private Student(Store store, String name, Grade grade, User createdBy) {
        this.store = store;
        this.createdBy = createdBy;
        this.status = StudentStatus.PENDING_CONSENT;
        rename(name, grade);
    }

    /**
     * 원장·실장이 보호자 서면 동의를 받고 등록한다 (설계 8.3 보수안: 등록과 동의 기록을 함께).
     * 동의가 있으므로 바로 ACTIVE + PIN 발급. 동의 기록 행은 호출한 쪽이 함께 저장한다
     */
    public static Student registerWithConsent(Store store, String name, Grade grade, User createdBy,
                                              IssuedPin pin, LocalDateTime now) {
        Student student = new Student(store, name, grade, createdBy);
        student.status = StudentStatus.ACTIVE;
        student.setPin(pin, now);
        return student;
    }

    public void rename(String name, Grade grade) {
        if (status == StudentStatus.CONSENT_WITHDRAWN) {
            throw new BusinessException(ErrorCode.STUDENT_NOT_ACTIVE);
        }
        this.name = name.strip();
        this.grade = grade;
    }

    // 잃어버렸거나 남이 알게 된 PIN을 바꾼다. 예전 PIN은 바로 못 쓴다
    public void reissuePin(IssuedPin pin, LocalDateTime now) {
        requireActive();
        setPin(pin, now);
    }

    // 퇴원: PIN을 비우고, 보관 기간이 지나면 파기한다
    public void leave(LocalDateTime now, int retentionDays) {
        requireActive();
        this.status = StudentStatus.LEFT;
        this.leftAt = now;
        this.purgeAfter = now.toLocalDate().plusDays(retentionDays);
        clearPin();
    }

    /**
     * 보호자 동의 철회: 바로 사용을 멈추고(PIN 삭제) 파기 대상이 된다 (개인정보보호법 제37조, 설계 8.4).
     * 퇴원한 학생도 철회할 수 있다 (보관 기간을 기다리지 않고 파기)
     */
    public void withdrawConsent(LocalDateTime now) {
        if (status == StudentStatus.CONSENT_WITHDRAWN) {
            throw new BusinessException(ErrorCode.CONSENT_NOT_GRANTED);
        }
        this.status = StudentStatus.CONSENT_WITHDRAWN;
        this.purgeAfter = now.toLocalDate();
        clearPin();
    }

    /** 포인트 원장에 행을 더할 때 잔액 캐시도 함께 (학생 행을 잠근 상태에서) */
    public void addPoints(int amount) {
        this.pointBalance += amount;
    }

    public boolean isActive() {
        return status == StudentStatus.ACTIVE;
    }

    public void requireActive() {
        if (!isActive()) {
            throw new BusinessException(ErrorCode.STUDENT_NOT_ACTIVE);
        }
    }

    private void setPin(IssuedPin pin, LocalDateTime now) {
        this.pinHmac = pin.hmac();
        this.pinKeyVersion = pin.keyVersion();
        this.pinIssuedAt = now;
    }

    private void clearPin() {
        this.pinHmac = null;
        this.pinKeyVersion = null;
        this.pinIssuedAt = null;
    }
}
