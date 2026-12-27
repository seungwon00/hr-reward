package com.seungwon.hrreward.studentattendance.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 보호자 출석 연락 (보호자 → 학원): 종류 + 날짜. 사유 칸은 없다 (설계 결정: 민감 정보 가능성).
 * 처리 전에는 보호자가 취소하고, 원장·실장이 확인하거나 반려한다. 처리 결과는 바꾸지 않는다
 */
@Getter
@Entity
@Table(name = "attendance_notices")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttendanceNotice extends BaseTimeEntity {

    /** 오늘부터 이만큼 뒤 날짜까지 보낼 수 있다 */
    public static final int MAX_DAYS_AHEAD = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false, updatable = false)
    private Long storeId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "guardian_user_id", nullable = false, updatable = false)
    private Long guardianUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private AttendanceNoticeType type;

    @Column(name = "notice_date", nullable = false, updatable = false)
    private LocalDate noticeDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttendanceNoticeStatus status;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    /**
     * @param today 서울 기준 오늘. 날짜는 오늘 ~ 오늘 + {@link #MAX_DAYS_AHEAD}일
     */
    public static AttendanceNotice send(Student student, Long guardianUserId, AttendanceNoticeType type, LocalDate date,
                                        LocalDate today) {
        if (date.isBefore(today) || date.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new BusinessException(ErrorCode.ATTENDANCE_NOTICE_DATE_INVALID);
        }
        AttendanceNotice notice = new AttendanceNotice();
        notice.storeId = student.getStore().getId();
        notice.student = student;
        notice.guardianUserId = guardianUserId;
        notice.type = type;
        notice.noticeDate = date;
        notice.status = AttendanceNoticeStatus.PENDING;
        return notice;
    }

    public void cancel(LocalDateTime now) {
        requirePending();
        this.status = AttendanceNoticeStatus.CANCELLED;
        this.cancelledAt = now;
    }

    public void confirm(Long managerUserId, LocalDateTime now) {
        decide(AttendanceNoticeStatus.CONFIRMED, managerUserId, now);
    }

    public void reject(Long managerUserId, LocalDateTime now) {
        decide(AttendanceNoticeStatus.REJECTED, managerUserId, now);
    }

    /** 확인하면 그날 회차를 사유 결석으로 바꾸는 연락인가 (결석만. 지각·조퇴는 판정 그대로) */
    public boolean excusesSessions() {
        return type == AttendanceNoticeType.ABSENT;
    }

    private void decide(AttendanceNoticeStatus result, Long managerUserId, LocalDateTime now) {
        requirePending();
        this.status = result;
        this.decidedBy = managerUserId;
        this.decidedAt = now;
    }

    private void requirePending() {
        if (status != AttendanceNoticeStatus.PENDING) {
            throw new BusinessException(ErrorCode.ATTENDANCE_NOTICE_ALREADY_CLOSED);
        }
    }
}
