package com.seungwon.hrreward.attendance.dto.response;

import com.seungwon.hrreward.attendance.domain.AttendanceCorrectionRequest;
import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.CorrectionPendingReason;
import com.seungwon.hrreward.attendance.domain.CorrectionReason;
import com.seungwon.hrreward.attendance.domain.CorrectionRequestStatus;
import com.seungwon.hrreward.attendance.domain.CorrectionRequestType;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 수정·추가 요청 한 건. currentClock*은 지금 반영된 시각, originalClock*은 버튼으로 찍은 원본 (추가 요청이거나 원본이 없으면 null).
 * pendingReason: 왜 승인이 필요했는지 (APPROVAL_MODE: 매장 설정, MANAGER_REVIEWED: 사장님·매니저가 확인한 기록)
 */
public record CorrectionRequestResponse(
        Long requestId,
        CorrectionRequestType type,
        CorrectionRequestStatus status,
        CorrectionPendingReason pendingReason,
        Long memberId,
        String memberName,
        Long attendanceId,
        Long scheduleId,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        LocalDateTime currentClockInAt,
        LocalDateTime currentClockOutAt,
        LocalDateTime originalClockInAt,
        LocalDateTime originalClockOutAt,
        LocalDateTime requestedClockInAt,
        LocalDateTime requestedClockOutAt,
        LocalDate attributedDate,
        LocalDate originalAttributedDate,
        CorrectionReason reasonCode,
        String reasonText,
        LocalDateTime requestedAt,
        LocalDateTime decidedAt,
        String decisionNote
) {

    public static CorrectionRequestResponse from(AttendanceCorrectionRequest request) {
        AttendanceRecord record = request.getRecord();
        WorkSchedule schedule = request.getSchedule();
        return new CorrectionRequestResponse(
                request.getId(),
                request.getType(),
                request.getStatus(),
                request.getPendingReason(),
                request.getMember().getId(),
                request.getMember().getUser().getName(),
                record != null ? record.getId() : null,
                schedule != null ? schedule.getId() : null,
                schedule != null ? schedule.getStartAt() : null,
                schedule != null ? schedule.getEndAt() : null,
                record != null ? record.getEffectiveClockInAt() : null,
                record != null ? record.getEffectiveClockOutAt() : null,
                record != null ? record.getClockInAt() : null,
                record != null ? record.getClockOutAt() : null,
                request.getRequestedClockInAt(),
                request.getRequestedClockOutAt(),
                request.getAttributedDate(),
                request.getOriginalAttributedDate(),
                request.getReasonCode(),
                request.getReasonText(),
                request.getRequestedAt(),
                request.getDecidedAt(),
                request.getDecisionNote());
    }
}
