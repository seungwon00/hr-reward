package com.seungwon.hrreward.attendance.dto.response;

import com.seungwon.hrreward.attendance.domain.AttendanceRecordHistory;
import com.seungwon.hrreward.attendance.domain.AttendanceSource;
import com.seungwon.hrreward.attendance.domain.CorrectionReason;
import com.seungwon.hrreward.store.domain.StoreRole;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 마감 화면 "수정한 기록" 한 줄: 원본 시각, 반영 시각, 마지막 반영의 사유와 한 사람.
 * 마지막 반영 이력이 없으면(V9 이전 데이터 등) 사유·사람은 null
 */
public record CorrectedRecordResponse(
        Long attendanceId,
        Long memberId,
        String memberName,
        Long scheduleId,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        LocalDate attributedDate,
        AttendanceSource source,
        LocalDateTime originalClockInAt,
        LocalDateTime originalClockOutAt,
        LocalDateTime clockInAt,
        LocalDateTime clockOutAt,
        CorrectionReason reasonCode,
        String reasonText,
        String correctedByName,
        StoreRole correctedByRole,
        LocalDateTime correctedAt
) {

    public static CorrectedRecordResponse of(WorkItemResponse item, LocalDate attributedDate,
                                             AttendanceRecordHistory latest) {
        return new CorrectedRecordResponse(item.attendanceId(), item.memberId(), item.memberName(), item.scheduleId(),
                item.scheduledStartAt(), item.scheduledEndAt(), attributedDate, item.source(),
                item.originalClockInAt(), item.originalClockOutAt(), item.clockInAt(), item.clockOutAt(),
                latest != null ? latest.getReasonCode() : null,
                latest != null ? latest.getReasonText() : null,
                latest != null ? latest.getActor().getName() : null,
                latest != null ? latest.getActorRole() : null,
                latest != null ? latest.getOccurredAt() : null);
    }
}
