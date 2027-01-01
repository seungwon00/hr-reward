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
import java.time.Period;

/**
 * 학원 학생. 앱 계정 없이 태블릿 PIN으로 출석한다.
 * 최소 정보(이름·학년)와 선택 정보(생년월일·소속 반)만 둔다. 생년월일은 원장·실장만 본다(설계 academy.md 15.2). PIN은 HMAC만 저장하고 ACTIVE일 때만 있다 — 비활성이 되면 비워서 번호를 풀어 준다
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

    // 학생 계정(users.account_type = CHILD). 학생당 1개, 없을 수 있다. 연결·해제는 학생 계정 관리(studentaccount)에서
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "grade", nullable = false, length = 10)
    private Grade grade;

    // 선택. 원장·실장만 입력·조회한다. 동의 철회 때 바로 비운다
    @Column(name = "birth_date")
    private LocalDate birthDate;

    // 소속 반 (수업 반과 별개). 없을 수 있다
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id")
    private StudentGroup group;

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

    // 이 날짜가 지나면 개인정보를 파기한다 (studentpurge.StudentPurgeJob, 당일까지는 남는다)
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

    /**
     * 선택 정보: 생년월일(오늘보다 이전), 소속 반(열린 반, 같은 학원 — 확인은 서비스). null이면 비운다
     */
    public void changeDetails(LocalDate birthDate, StudentGroup group, LocalDate today) {
        if (status == StudentStatus.CONSENT_WITHDRAWN) {
            throw new BusinessException(ErrorCode.STUDENT_NOT_ACTIVE);
        }
        if (birthDate != null && !birthDate.isBefore(today)) {
            throw new BusinessException(ErrorCode.STUDENT_BIRTH_DATE_INVALID);
        }
        this.birthDate = birthDate;
        this.group = group;
    }

    /** 만 나이 (생일 당일부터 한 살 더). 생년월일이 없으면 null */
    public Integer ageOn(LocalDate today) {
        return birthDate == null ? null : Period.between(birthDate, today).getYears();
    }

    /**
     * 만 14세 미만인가 (법정대리인 동의 필요, 개인정보보호법 제22조의2). 생년월일이 없으면 미만으로 본다 — 안전한 기본값.
     * 보호자 기능(PR 6)이 쓴다
     */
    public boolean isUnder14(LocalDate today) {
        Integer age = ageOn(today);
        return age == null || age < 14;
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
        withdrawConsent(now, 0);
    }

    /**
     * @param graceDays 파기까지 기다리는 날 수. 원장 서면 철회는 0(당일), 학부모 앱 철회는 유예를 둔다 —
     *                  그 사이 원장이 서면 동의를 다시 기록하면 되살린다({@link #restoreConsent})
     */
    public void withdrawConsent(LocalDateTime now, int graceDays) {
        if (status == StudentStatus.CONSENT_WITHDRAWN) {
            throw new BusinessException(ErrorCode.CONSENT_NOT_GRANTED);
        }
        this.status = StudentStatus.CONSENT_WITHDRAWN;
        this.purgeAfter = now.toLocalDate().plusDays(graceDays);
        this.birthDate = null;
        clearPin();
    }

    /**
     * 철회 뒤 파기 전(파기 예정일까지)에 원장이 서면 동의를 다시 받았다: 파기 예정을 비우고 수강 중으로 되돌린다.
     * 예전 PIN은 철회 때 지웠으므로 새 PIN을 준다. 수강·생년월일은 원장이 다시 등록한다. 퇴원 뒤 철회한 학생은 되돌리지 않는다
     */
    public void restoreConsent(IssuedPin pin, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        if (status != StudentStatus.CONSENT_WITHDRAWN || leftAt != null
                || purgeAfter == null || today.isAfter(purgeAfter)) {
            throw new BusinessException(ErrorCode.STUDENT_NOT_ACTIVE);
        }
        this.status = StudentStatus.ACTIVE;
        this.purgeAfter = null;
        setPin(pin, now);
    }

    /**
     * 보관 기간 안인가: 파기 예정이 없거나 파기 예정일이 아직 안 지났다 (당일까지 남는다).
     * 지났으면 파기 배치가 아직 돌지 않았어도 이미 파기된 것으로 본다 (원장·학부모 화면 모두)
     */
    public boolean isRetainedOn(LocalDate today) {
        return purgeAfter == null || !today.isAfter(purgeAfter);
    }

    /**
     * 학부모·학생 본인이 볼 수 있나: 수강 중이거나 퇴원 뒤 보관 기간 안 (파기 예정일 당일까지).
     * 동의를 철회했거나 보관 기간이 지났으면 볼 수 없다
     */
    public boolean isViewableOn(LocalDate today) {
        return (status == StudentStatus.ACTIVE || status == StudentStatus.LEFT) && isRetainedOn(today);
    }

    public boolean isConsentWithdrawn() {
        return status == StudentStatus.CONSENT_WITHDRAWN;
    }

    /** 포인트 원장에 행을 더할 때 잔액 캐시도 함께 (학생 행을 잠근 상태에서) */
    public void addPoints(int amount) {
        this.pointBalance += amount;
    }

    /** 학생 계정을 연결한다. 이미 있으면 L002 (학생 행을 잠근 상태에서 부른다) */
    public void linkAccount(User account) {
        if (user != null) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_EXISTS);
        }
        this.user = account;
    }

    public void unlinkAccount() {
        this.user = null;
    }

    public boolean hasAccount() {
        return user != null;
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
