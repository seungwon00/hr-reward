package com.seungwon.hrreward.attendance.dto.response;

import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.WorkStatus;
import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.store.domain.StoreMember;

import java.time.LocalDateTime;

/**
 * 근무 항목: 일정 1건(출근 여부 무관) 또는 일정 외 출근 1건.
 * 일정 필드는 일정 외 근무면 null, 출퇴근 필드는 출근 전이면 null.
 * workMinutes는 퇴근 완료일 때만 값이 있다 (체류시간 - 차감 휴게).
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
        Long workMinutes
) {

    public static WorkItemResponse of(WorkSchedule schedule, AttendanceRecord record, WorkStatusPolicy.Result result) {
        StoreMember member = schedule != null ? schedule.getMember() : record.getMember();
        return new WorkItemResponse(
                schedule != null ? schedule.getId() : null,
                record != null ? record.getId() : null,
                member.getId(),
                member.getUser().getName(),
                schedule != null ? schedule.getStartAt() : null,
                schedule != null ? schedule.getEndAt() : null,
                schedule != null ? schedule.getBreakMinutes() : null,
                record != null ? record.getClockInAt() : null,
                record != null ? record.getClockOutAt() : null,
                result.status(),
                result.late(),
                result.earlyLeave(),
                result.unscheduled(),
                result.workMinutes());
    }
}
