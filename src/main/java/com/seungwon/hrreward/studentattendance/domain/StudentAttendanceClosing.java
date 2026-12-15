package com.seungwon.hrreward.studentattendance.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import java.time.YearMonth;

/**
 * 학생 월 마감 (직원 근태 마감과 별개, 설계 academy.md 5.4). 취소해도 행을 남기고 cancelled_*를 채운다.
 * 마감된 달의 방문·사유 결석은 바꿀 수 없다 (E010)
 */
@Getter
@Entity
@Table(name = "student_attendance_closings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentAttendanceClosing extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false, updatable = false)
    private LocalDate periodEnd;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "closed_by", nullable = false, updatable = false)
    private User closedBy;

    @Column(name = "closed_at", nullable = false, updatable = false)
    private LocalDateTime closedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    // 같은 달의 활성 마감 1개 제약용 생성 컬럼
    @Column(name = "active_store_id", insertable = false, updatable = false)
    private Long activeStoreId;

    private StudentAttendanceClosing(Store store, YearMonth month, User closedBy, LocalDateTime now) {
        this.store = store;
        this.periodStart = month.atDay(1);
        this.periodEnd = month.atEndOfMonth();
        this.closedBy = closedBy;
        this.closedAt = now;
    }

    /** 끝난 달만 마감한다 */
    public static StudentAttendanceClosing close(Store store, YearMonth month, User closedBy, LocalDateTime now) {
        if (!month.atEndOfMonth().isBefore(now.toLocalDate())) {
            throw new BusinessException(ErrorCode.STUDENT_CLOSING_NOT_ALLOWED);
        }
        return new StudentAttendanceClosing(store, month, closedBy, now);
    }

    public void cancel(User by, LocalDateTime now) {
        if (cancelledAt != null) {
            throw new BusinessException(ErrorCode.CLOSING_NOT_FOUND);
        }
        this.cancelledBy = by;
        this.cancelledAt = now;
    }

    public YearMonth month() {
        return YearMonth.from(periodStart);
    }
}
