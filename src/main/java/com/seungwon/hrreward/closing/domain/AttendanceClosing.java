package com.seungwon.hrreward.closing.domain;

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
 * 근태 마감 1건. 기간 안에 귀속된 근무(일정 시작일, 일정 외 근무는 출근일)는 마감 후 바꿀 수 없다.
 * 취소해도 행은 남기고 취소자·시각만 기록한다 (마감·취소 이력).
 */
@Getter
@Entity
@Table(name = "attendance_closings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttendanceClosing extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false)
    private Store store;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    // 포함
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

    // DB 생성 컬럼. 메모리 값이 DB와 다를 수 있어 getter 없이 둔다
    @Getter(AccessLevel.NONE)
    @Column(name = "active_store_id", insertable = false, updatable = false)
    private Long activeStoreId;

    private AttendanceClosing(Store store, YearMonth month, User closedBy, LocalDateTime closedAt) {
        this.store = store;
        this.periodStart = month.atDay(1);
        this.periodEnd = month.atEndOfMonth();
        this.closedBy = closedBy;
        this.closedAt = closedAt;
    }

    /** 월 마감. 기간이 끝난 달만 마감할 수 있다 (now는 서울 기준) */
    public static AttendanceClosing closeMonth(Store store, YearMonth month, User closedBy, LocalDateTime now) {
        if (!month.isBefore(YearMonth.from(now))) {
            throw new BusinessException(ErrorCode.CLOSING_PERIOD_NOT_ENDED);
        }
        return new AttendanceClosing(store, month, closedBy, now);
    }

    // 보상 지급 이력 확인은 보상 기능(다음 PR)에서 서비스에 추가한다
    public void cancel(User cancelledBy, LocalDateTime now) {
        if (isCancelled()) {
            throw new BusinessException(ErrorCode.CLOSING_NOT_FOUND);
        }
        this.cancelledBy = cancelledBy;
        this.cancelledAt = now;
    }

    public boolean isCancelled() {
        return cancelledAt != null;
    }

    public YearMonth getMonth() {
        return YearMonth.from(periodStart);
    }
}
