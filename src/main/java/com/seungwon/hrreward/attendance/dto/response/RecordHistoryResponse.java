package com.seungwon.hrreward.attendance.dto.response;

import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.AttendanceRecordHistory;
import com.seungwon.hrreward.attendance.domain.AttendanceSource;
import com.seungwon.hrreward.attendance.domain.CorrectionAction;
import com.seungwon.hrreward.attendance.domain.CorrectionReason;
import com.seungwon.hrreward.store.domain.AttendanceCorrectionMode;
import com.seungwon.hrreward.store.domain.StoreRole;

import java.time.LocalDateTime;
import java.util.List;

// "수정됨"을 눌렀을 때: 원본, 지금 반영된 시각, 이력(오래된 순)
public record RecordHistoryResponse(
        Long attendanceId,
        Long memberId,
        String memberName,
        AttendanceSource source,
        LocalDateTime originalClockInAt,
        LocalDateTime originalClockOutAt,
        LocalDateTime clockInAt,
        LocalDateTime clockOutAt,
        boolean corrected,
        boolean managerReviewed,
        boolean voided,
        List<Entry> histories
) {

    public record Entry(
            CorrectionAction action,
            Long requestId,
            String actorName,
            StoreRole actorRole,
            AttendanceCorrectionMode correctionMode,
            LocalDateTime beforeClockInAt,
            LocalDateTime beforeClockOutAt,
            LocalDateTime afterClockInAt,
            LocalDateTime afterClockOutAt,
            CorrectionReason reasonCode,
            String reasonText,
            LocalDateTime occurredAt
    ) {

        static Entry from(AttendanceRecordHistory h) {
            return new Entry(h.getAction(), h.getRequest() != null ? h.getRequest().getId() : null,
                    h.getActor().getName(), h.getActorRole(), h.getCorrectionMode(), h.getBeforeClockInAt(),
                    h.getBeforeClockOutAt(), h.getAfterClockInAt(), h.getAfterClockOutAt(), h.getReasonCode(),
                    h.getReasonText(), h.getOccurredAt());
        }
    }

    public static RecordHistoryResponse of(AttendanceRecord record, List<AttendanceRecordHistory> histories) {
        return new RecordHistoryResponse(record.getId(), record.getMember().getId(),
                record.getMember().getUser().getName(), record.getSource(), record.getClockInAt(),
                record.getClockOutAt(), record.getEffectiveClockInAt(), record.getEffectiveClockOutAt(),
                record.isCorrected(), record.isManagerReviewed(), record.isVoided(),
                histories.stream().map(Entry::from).toList());
    }
}
