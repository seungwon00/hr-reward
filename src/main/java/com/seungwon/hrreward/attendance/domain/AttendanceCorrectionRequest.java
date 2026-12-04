package com.seungwon.hrreward.attendance.domain;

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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 직원의 출퇴근 기록 수정·추가 요청 (승인 후 반영 모드, 또는 관리자가 확인한 기록).
 * 승인되기 전까지 기록은 바뀌지 않는다. 기록 하나·일정 하나당 대기 요청은 1개 (DB 생성 컬럼 UNIQUE).
 * 귀속일이 바뀌는 수정(일정 외 근무를 다른 달로 옮김)은 원래 귀속일과 새 귀속일 두 달 모두의 마감을 막는다.
 */
@Getter
@Entity
@Table(name = "attendance_correction_requests")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttendanceCorrectionRequest extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    // 기록의 주인 (요청한 직원)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_member_id", nullable = false, updatable = false)
    private StoreMember member;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 10, updatable = false)
    private CorrectionRequestType type;

    // EDIT: 고칠 기록. ADD: 승인되면 새로 만든 기록
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attendance_record_id")
    private AttendanceRecord record;

    // ADD를 일정에 연결할 때
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id", updatable = false)
    private WorkSchedule schedule;

    @Column(name = "requested_clock_in_at", nullable = false, updatable = false)
    private LocalDateTime requestedClockInAt;

    @Column(name = "requested_clock_out_at", nullable = false, updatable = false)
    private LocalDateTime requestedClockOutAt;

    // 요청대로 반영됐을 때의 귀속일
    @Column(name = "attributed_date", nullable = false, updatable = false)
    private LocalDate attributedDate;

    // 요청 시점 기록의 귀속일 (ADD는 attributedDate와 같다)
    @Column(name = "original_attributed_date", nullable = false, updatable = false)
    private LocalDate originalAttributedDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", length = 30, updatable = false)
    private CorrectionReason reasonCode;

    @Column(name = "reason_text", length = 200, updatable = false)
    private String reasonText;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CorrectionRequestStatus status;

    // 왜 승인이 필요했는지 (매장 모드 / 관리자가 확인한 기록)
    @Enumerated(EnumType.STRING)
    @Column(name = "pending_reason", nullable = false, length = 20, updatable = false)
    private CorrectionPendingReason pendingReason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by", nullable = false, updatable = false)
    private User requestedBy;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private User decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "decision_note", length = 200)
    private String decisionNote;

    // DB 생성 컬럼. 대기 중이면 기록·일정 id (UNIQUE로 대기 요청 1개 보장)
    @Getter(AccessLevel.NONE)
    @Column(name = "pending_record_id", insertable = false, updatable = false)
    private Long pendingRecordId;

    @Getter(AccessLevel.NONE)
    @Column(name = "pending_schedule_id", insertable = false, updatable = false)
    private Long pendingScheduleId;

    private AttendanceCorrectionRequest(AttendanceRecord record, StoreMember member, WorkSchedule schedule,
                                        CorrectionRequestType type, CorrectionDraft draft,
                                        LocalDate originalAttributedDate, CorrectionPendingReason pendingReason,
                                        User requestedBy, LocalDateTime now) {
        this.store = member.getStore();
        this.member = member;
        this.type = type;
        this.record = record;
        this.schedule = schedule;
        this.requestedClockInAt = draft.clockInAt();
        this.requestedClockOutAt = draft.clockOutAt();
        this.attributedDate = AttendanceRecord.attributedDate(schedule, draft.clockInAt());
        this.originalAttributedDate = originalAttributedDate;
        this.reasonCode = draft.reasonCode();
        this.reasonText = draft.reasonText();
        this.status = CorrectionRequestStatus.PENDING;
        this.pendingReason = pendingReason;
        this.requestedBy = requestedBy;
        this.requestedAt = now;
    }

    public static AttendanceCorrectionRequest edit(AttendanceRecord record, CorrectionDraft draft,
                                                   CorrectionPendingReason pendingReason, User requestedBy,
                                                   LocalDateTime now) {
        return new AttendanceCorrectionRequest(record, record.getMember(), record.getSchedule(),
                CorrectionRequestType.EDIT, draft, record.attributedDate(), pendingReason, requestedBy, now);
    }

    public static AttendanceCorrectionRequest add(StoreMember member, WorkSchedule schedule, CorrectionDraft draft,
                                                  CorrectionPendingReason pendingReason, User requestedBy,
                                                  LocalDateTime now) {
        return new AttendanceCorrectionRequest(null, member, schedule, CorrectionRequestType.ADD, draft,
                AttendanceRecord.attributedDate(schedule, draft.clockInAt()), pendingReason, requestedBy, now);
    }

    // ADD는 승인하면서 만든 기록을 연결한다
    public void approve(User decider, AttendanceRecord appliedRecord, LocalDateTime now) {
        decide(CorrectionRequestStatus.APPROVED, decider, null, now);
        this.record = appliedRecord;
    }

    public void reject(User decider, String note, LocalDateTime now) {
        decide(CorrectionRequestStatus.REJECTED, decider, note, now);
    }

    public void cancel(User requester, LocalDateTime now) {
        decide(CorrectionRequestStatus.CANCELLED, requester, null, now);
    }

    public boolean isPending() {
        return status == CorrectionRequestStatus.PENDING;
    }

    public CorrectionDraft toDraft() {
        return new CorrectionDraft(requestedClockInAt, requestedClockOutAt, reasonCode, reasonText);
    }

    private void decide(CorrectionRequestStatus next, User decider, String note, LocalDateTime now) {
        if (!isPending()) {
            throw new BusinessException(ErrorCode.CORRECTION_REQUEST_DECIDED);
        }
        this.status = next;
        this.decidedBy = decider;
        this.decidedAt = now;
        this.decisionNote = note;
    }
}
