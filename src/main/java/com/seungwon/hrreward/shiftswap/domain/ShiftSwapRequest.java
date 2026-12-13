package com.seungwon.hrreward.shiftswap.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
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

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 대타 요청. 일정 하나당 열린 요청은 1개 (DB 생성 컬럼 UNIQUE).
 * 상태 전이는 모두 그 일정의 현재 담당자 행을 잠근 트랜잭션 안에서 일어난다 (ShiftSwapService).
 * 원래 담당자는 바뀌지 않고, 지금 담당자는 일정(work_schedules.store_member_id)이 가진다.
 * 일정이 삭제되면 schedule은 NULL이 되고, 시간은 올릴 때 남긴 스냅샷으로 보여 준다
 */
@Getter
@Entity
@Table(name = "shift_swap_requests")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ShiftSwapRequest extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    // 일정 삭제 시 일괄 UPDATE로만 NULL이 된다
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id", updatable = false)
    private WorkSchedule schedule;

    @Column(name = "shift_start_at", nullable = false, updatable = false)
    private LocalDateTime shiftStartAt;

    @Column(name = "shift_end_at", nullable = false, updatable = false)
    private LocalDateTime shiftEndAt;

    @Column(name = "shift_break_minutes", nullable = false, updatable = false)
    private int shiftBreakMinutes;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "original_member_id", nullable = false, updatable = false)
    private StoreMember originalMember;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ShiftSwapStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by", nullable = false, updatable = false)
    private User requestedBy;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taker_member_id")
    private StoreMember takerMember;

    @Column(name = "taken_at")
    private LocalDateTime takenAt;

    // 자동 취소(일정 수정·삭제·퇴사)는 NULL
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_reason", length = 20)
    private ShiftSwapCancelReason cancelReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reverted_by")
    private User revertedBy;

    @Column(name = "reverted_at")
    private LocalDateTime revertedAt;

    // 마감 때 일괄로만 기록한다 (PR 1b). 값은 근무 시작 시각
    @Column(name = "expired_at")
    private LocalDateTime expiredAt;

    // DB 생성 컬럼. 열린 요청이면 일정 id (UNIQUE로 일정당 열린 요청 1개)
    @Getter(AccessLevel.NONE)
    @Column(name = "open_schedule_id", insertable = false, updatable = false)
    private Long openScheduleId;

    private ShiftSwapRequest(WorkSchedule schedule, User requestedBy, LocalDateTime now) {
        this.store = schedule.getStore();
        this.schedule = schedule;
        this.shiftStartAt = schedule.getStartAt();
        this.shiftEndAt = schedule.getEndAt();
        this.shiftBreakMinutes = schedule.getBreakMinutes();
        this.originalMember = schedule.getMember();
        this.status = ShiftSwapStatus.OPEN;
        this.requestedBy = requestedBy;
        this.requestedAt = now;
    }

    // 지금 담당자의 근무를 올린다. 시작 전·마감·출근 연결 확인은 일정 쪽(ScheduleService.requireSwappable)이 한다
    public static ShiftSwapRequest open(WorkSchedule schedule, User requestedBy, LocalDateTime now) {
        return new ShiftSwapRequest(schedule, requestedBy, now);
    }

    // 선착순 확정. 일정 담당자 변경은 서비스가 같은 트랜잭션에서 한다
    public void take(StoreMember taker, LocalDateTime now) {
        requireOpen(now);
        if (taker.getId().equals(originalMember.getId())) {
            throw new BusinessException(ErrorCode.SWAP_OWN_SHIFT);
        }
        this.status = ShiftSwapStatus.TAKEN;
        this.takerMember = taker;
        this.takenAt = now;
    }

    public void cancel(User cancelledBy, LocalDateTime now) {
        requireOpen(now);
        this.status = ShiftSwapStatus.CANCELLED;
        this.cancelledBy = cancelledBy;
        this.cancelledAt = now;
        this.cancelReason = ShiftSwapCancelReason.USER;
    }

    public void revert(User revertedBy, LocalDateTime now) {
        if (status != ShiftSwapStatus.TAKEN) {
            throw new BusinessException(ErrorCode.SWAP_NOT_TAKEN);
        }
        if (!shiftStartAt.isAfter(now)) {
            throw new BusinessException(ErrorCode.SWAP_SHIFT_STARTED);
        }
        this.status = ShiftSwapStatus.REVERTED;
        this.revertedBy = revertedBy;
        this.revertedAt = now;
    }

    /**
     * 시작 시각이 지난 OPEN은 만료로 보인다. 받기·취소에서는 DB에 쓰지 않고 W009만 던진다
     * (예외로 롤백되니 저장해도 남지 않는다). DB에 EXPIRED를 쓰는 건 마감 때뿐이다
     */
    private void requireOpen(LocalDateTime now) {
        if (status != ShiftSwapStatus.OPEN) {
            throw new BusinessException(ErrorCode.SWAP_NOT_OPEN);
        }
        if (!shiftStartAt.isAfter(now)) {
            throw new BusinessException(ErrorCode.SWAP_SHIFT_STARTED);
        }
    }

    // 응답에 쓰는 상태: 시작 시각이 지난 OPEN은 EXPIRED
    public ShiftSwapStatus effectiveStatus(LocalDateTime now) {
        return status == ShiftSwapStatus.OPEN && !shiftStartAt.isAfter(now) ? ShiftSwapStatus.EXPIRED : status;
    }

    public long shiftWorkMinutes() {
        return Duration.between(shiftStartAt, shiftEndAt).toMinutes() - shiftBreakMinutes;
    }

    public boolean isRequestedBy(Long userId) {
        return requestedBy.getId().equals(userId);
    }
}
