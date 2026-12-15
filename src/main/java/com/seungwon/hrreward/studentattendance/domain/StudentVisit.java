package com.seungwon.hrreward.studentattendance.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.student.domain.Student;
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
 * 학생 등원·하원 기록 (설계 academy.md 3.4). checkInAt·checkOutAt은 원본이라 바꾸지 않고, 원장 수정은 effective 시각만 바꾼다.
 * 학생당 열린 방문(등원만 한 상태)은 1개 (open_student_id 생성 컬럼 유니크)
 */
@Getter
@Entity
@Table(name = "student_visits")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentVisit extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "check_in_at", nullable = false, updatable = false)
    private LocalDateTime checkInAt;

    @Column(name = "check_out_at")
    private LocalDateTime checkOutAt;

    @Column(name = "missed_check_out_at")
    private LocalDateTime missedCheckOutAt;

    @Column(name = "effective_check_in_at", nullable = false)
    private LocalDateTime effectiveCheckInAt;

    @Column(name = "effective_check_out_at")
    private LocalDateTime effectiveCheckOutAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20, updatable = false)
    private VisitSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "presence_method", nullable = false, length = 20, updatable = false)
    private PresenceMethod presenceMethod;

    // 태블릿 (kiosk_devices.id). 다른 도메인이라 id만 둔다
    @Column(name = "device_id", updatable = false)
    private Long deviceId;

    // 수동 추가한 원장·실장 (users.id)
    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Column(name = "corrected_by")
    private Long correctedBy;

    @Column(name = "voided_at")
    private LocalDateTime voidedAt;

    @Column(name = "voided_by")
    private Long voidedBy;

    // 학생당 열린 방문 1개 제약용 생성 컬럼 (DB가 계산)
    @Column(name = "open_student_id", insertable = false, updatable = false)
    private Long openStudentId;

    private StudentVisit(Store store, Student student, LocalDateTime checkInAt, VisitSource source,
                         PresenceMethod presenceMethod, Long deviceId, Long createdBy) {
        this.store = store;
        this.student = student;
        this.checkInAt = checkInAt;
        this.effectiveCheckInAt = checkInAt;
        this.source = source;
        this.presenceMethod = presenceMethod;
        this.deviceId = deviceId;
        this.createdBy = createdBy;
    }

    /** 태블릿 PIN 등원 */
    public static StudentVisit checkInAtKiosk(Store store, Student student, Long deviceId, LocalDateTime now) {
        return new StudentVisit(store, student, now, VisitSource.KIOSK, PresenceMethod.KIOSK_PIN, deviceId, null);
    }

    /** 원장·실장이 방문을 직접 추가한다 (태블릿을 못 쓴 날 등). 등원·하원을 모두 적는다 */
    public static StudentVisit addManually(Store store, Student student, LocalDateTime checkIn, LocalDateTime checkOut,
                                           Long userId, LocalDateTime now) {
        requireValidRange(checkIn, checkOut, now);
        StudentVisit visit = new StudentVisit(store, student, checkIn, VisitSource.MANUAL, PresenceMethod.MANUAL,
                null, userId);
        visit.checkOutAt = checkOut;
        visit.effectiveCheckOutAt = checkOut;
        return visit;
    }

    /** 태블릿 PIN 하원 */
    public void checkOut(LocalDateTime now) {
        if (!isOpen()) {
            throw new BusinessException(ErrorCode.KIOSK_CONFIRM_EXPIRED);
        }
        this.checkOutAt = now;
        this.effectiveCheckOutAt = now;
    }

    /** 등원한 날 23:59까지 하원이 없었다: 하원 기록 없이 닫는다 (다음 등원이나 조회 때 늦게 처리) */
    public void closeMissedCheckOut() {
        if (isOpen()) {
            this.missedCheckOutAt = checkInAt.toLocalDate().atTime(StudentSessionPolicy.CHECK_OUT_DEADLINE);
        }
    }

    /**
     * 원장 수정: 판정에 쓰는 시각만 바꾼다 (원본은 그대로). 아직 안에 있는 방문은 하원 뒤에 고친다.
     * 하원 기록 없이 닫힌 방문은 하원 시각을 비워 둘 수 있다
     */
    public void correct(LocalDateTime checkIn, LocalDateTime checkOut, Long userId, LocalDateTime now) {
        requireNotVoided();
        if (isOpen()) {
            throw new BusinessException(ErrorCode.STUDENT_VISIT_IN_PROGRESS);
        }
        if (checkOut == null && missedCheckOutAt == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "하원 시각을 입력해 주세요.");
        }
        requireValidRange(checkIn, checkOut, now);
        this.effectiveCheckInAt = checkIn;
        this.effectiveCheckOutAt = checkOut;
        this.correctedBy = userId;
    }

    /** 무효 처리 (잘못 누른 PIN 등). 판정에서 빠진다. 열린 방문이면 닫힌 것으로 본다 */
    public void voidBy(Long userId, LocalDateTime now) {
        requireNotVoided();
        this.voidedAt = now;
        this.voidedBy = userId;
    }

    public boolean isOpen() {
        return checkOutAt == null && missedCheckOutAt == null && voidedAt == null;
    }

    public boolean isVoided() {
        return voidedAt != null;
    }

    public VisitSpan toSpan() {
        return new VisitSpan(effectiveCheckInAt, effectiveCheckOutAt, missedCheckOutAt != null);
    }

    private void requireNotVoided() {
        if (isVoided()) {
            throw new BusinessException(ErrorCode.STUDENT_VISIT_VOIDED);
        }
    }

    private static void requireValidRange(LocalDateTime checkIn, LocalDateTime checkOut, LocalDateTime now) {
        if (checkOut != null && !checkOut.isAfter(checkIn)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "하원 시각은 등원 시각보다 늦어야 합니다.");
        }
        if (checkIn.isAfter(now) || (checkOut != null && checkOut.isAfter(now))) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "아직 지나지 않은 시각은 입력할 수 없습니다.");
        }
        if (checkOut != null && !checkOut.toLocalDate().equals(checkIn.toLocalDate())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "등원과 하원은 같은 날이어야 합니다.");
        }
    }
}
