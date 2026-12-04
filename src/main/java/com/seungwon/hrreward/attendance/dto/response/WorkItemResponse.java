package com.seungwon.hrreward.attendance.dto.response;

import com.seungwon.hrreward.attendance.domain.AttendanceCorrectionRequest;
import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.AttendanceSource;
import com.seungwon.hrreward.attendance.domain.CorrectionPendingReason;
import com.seungwon.hrreward.attendance.domain.CorrectionRequestType;
import com.seungwon.hrreward.attendance.domain.WorkStatus;
import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.store.domain.StoreMember;

import java.time.LocalDateTime;

/**
 * 근무 항목: 일정 1건(출근 여부 무관) 또는 일정 외 출근 1건.
 * 일정 필드는 일정 외 근무면 null, 출퇴근 필드는 출근 전이면 null.
 * clockInAt·clockOutAt은 반영된 시각이고, 원본은 originalClockInAt·originalClockOutAt (나중에 추가한 기록은 null).
 * workMinutes는 퇴근 완료일 때만 값이 있다 (체류시간 - 차감 휴게).
 * - corrected: 나중에 추가했거나 반영 시각이 원본과 다르다 ("수정됨")
 * - managerReviewed: 사장님·매니저가 직접 고치거나 되돌린 기록이라 직원 본인의 수정은 승인이 필요하다
 * - pendingRequest: 이 기록(또는 이 일정에 추가하려는) 승인 대기 요청
 */
public record WorkItemResponse(
        Long scheduleId,
        Long attendanceId,
        Long memberId,
        String memberName,
        LocalDateTime scheduledStartAt,
        LocalDateTime scheduledEndAt,
        Integer breakMinutes,
        LocalDateTime clockInAt,
        LocalDateTime clockOutAt,
        WorkStatus status,
        boolean late,
        boolean earlyLeave,
        boolean unscheduled,
        Long workMinutes,
        LocalDateTime originalClockInAt,
        LocalDateTime originalClockOutAt,
        AttendanceSource source,
        boolean corrected,
        boolean managerReviewed,
        PendingCorrection pendingRequest
) {

    public record PendingCorrection(Long requestId, CorrectionRequestType type, LocalDateTime clockInAt,
                                    LocalDateTime clockOutAt, CorrectionPendingReason pendingReason,
                                    LocalDateTime requestedAt) {

        public static PendingCorrection from(AttendanceCorrectionRequest request) {
            return request == null ? null : new PendingCorrection(request.getId(), request.getType(),
                    request.getRequestedClockInAt(), request.getRequestedClockOutAt(), request.getPendingReason(),
                    request.getRequestedAt());
        }
    }

    public static WorkItemResponse of(WorkSchedule schedule, AttendanceRecord record, WorkStatusPolicy.Result result,
                                      AttendanceCorrectionRequest pending) {
        StoreMember member = schedule != null ? schedule.getMember() : record.getMember();
        return new WorkItemResponse(
                schedule != null ? schedule.getId() : null,
                record != null ? record.getId() : null,
                member.getId(),
                member.getUser().getName(),
                schedule != null ? schedule.getStartAt() : null,
                schedule != null ? schedule.getEndAt() : null,
                schedule != null ? schedule.getBreakMinutes() : null,
                record != null ? record.getEffectiveClockInAt() : null,
                record != null ? record.getEffectiveClockOutAt() : null,
                result.status(),
                result.late(),
                result.earlyLeave(),
                result.unscheduled(),
                result.workMinutes(),
                record != null ? record.getClockInAt() : null,
                record != null ? record.getClockOutAt() : null,
                record != null ? record.getSource() : null,
                record != null && record.isCorrected(),
                record != null && record.isManagerReviewed(),
                PendingCorrection.from(pending));
    }
}
