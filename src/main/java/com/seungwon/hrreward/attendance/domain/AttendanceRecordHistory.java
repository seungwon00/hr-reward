package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.store.domain.AttendanceCorrectionMode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreRole;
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

import java.time.LocalDateTime;

/**
 * 출퇴근 기록 수정 이력 1건. INSERT만 하고 바꾸지 않는다 (상태 변경 메서드 없음).
 * 누가(그 시점의 역할), 언제, 어떤 수정 방식에서, 변경 전·후 반영 시각, 사유를 남긴다.
 * 아직 기록이 없는 추가 요청(REQUESTED·REJECTED·CANCELLED)은 record 없이 request만 가리킨다.
 */
@Getter
@Entity
@Table(name = "attendance_record_histories")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttendanceRecordHistory extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    // 기록의 주인
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_member_id", nullable = false, updatable = false)
    private StoreMember member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attendance_record_id", updatable = false)
    private AttendanceRecord record;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "correction_request_id", updatable = false)
    private AttendanceCorrectionRequest request;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 20, updatable = false)
    private CorrectionAction action;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_user_id", nullable = false, updatable = false)
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", nullable = false, length = 20, updatable = false)
    private StoreRole actorRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "correction_mode", nullable = false, length = 20, updatable = false)
    private AttendanceCorrectionMode correctionMode;

    @Column(name = "before_clock_in_at", updatable = false)
    private LocalDateTime beforeClockInAt;

    @Column(name = "before_clock_out_at", updatable = false)
    private LocalDateTime beforeClockOutAt;

    @Column(name = "after_clock_in_at", updatable = false)
    private LocalDateTime afterClockInAt;

    @Column(name = "after_clock_out_at", updatable = false)
    private LocalDateTime afterClockOutAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", length = 30, updatable = false)
    private CorrectionReason reasonCode;

    @Column(name = "reason_text", length = 200, updatable = false)
    private String reasonText;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private LocalDateTime occurredAt;

    /** 변경 전·후 반영 시각. 기록이 없던 쪽은 null */
    public record Times(LocalDateTime clockInAt, LocalDateTime clockOutAt) {

        public static final Times NONE = new Times(null, null);

        public static Times effectiveOf(AttendanceRecord record) {
            return record.isVoided() ? NONE : new Times(record.getEffectiveClockInAt(), record.getEffectiveClockOutAt());
        }
    }

    /** 누가 어떤 역할·모드에서 했는지 */
    public record Actor(User user, StoreRole role, AttendanceCorrectionMode mode) {
    }

    private AttendanceRecordHistory(StoreMember member, AttendanceRecord record, AttendanceCorrectionRequest request,
                                    CorrectionAction action, Actor actor, Times before, Times after,
                                    CorrectionReason reasonCode, String reasonText, LocalDateTime now) {
        this.store = member.getStore();
        this.member = member;
        this.record = record;
        this.request = request;
        this.action = action;
        this.actor = actor.user();
        this.actorRole = actor.role();
        this.correctionMode = actor.mode();
        this.beforeClockInAt = before.clockInAt();
        this.beforeClockOutAt = before.clockOutAt();
        this.afterClockInAt = after.clockInAt();
        this.afterClockOutAt = after.clockOutAt();
        this.reasonCode = reasonCode;
        this.reasonText = reasonText;
        this.occurredAt = now;
    }

    /** 기록에 대한 행동 (바로 반영된 수정·추가, 되돌리기, 무효 처리) */
    public static AttendanceRecordHistory ofRecord(AttendanceRecord record, CorrectionAction action, Actor actor,
                                                   Times before, CorrectionDraft draft, LocalDateTime now) {
        return new AttendanceRecordHistory(record.getMember(), record, null, action, actor, before,
                Times.effectiveOf(record), draft == null ? null : draft.reasonCode(),
                draft == null ? null : draft.reasonText(), now);
    }

    /** 요청에 대한 행동. after는 요청한 시각(요청·거절·취소) 또는 반영된 시각(승인) */
    public static AttendanceRecordHistory ofRequest(AttendanceCorrectionRequest request, CorrectionAction action,
                                                    Actor actor, Times before, Times after, LocalDateTime now) {
        return new AttendanceRecordHistory(request.getMember(), request.getRecord(), request, action, actor, before,
                after, request.getReasonCode(), request.getReasonText(), now);
    }
}
