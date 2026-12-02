package com.seungwon.hrreward.schedule.dto.response;

import com.seungwon.hrreward.schedule.domain.WorkSchedule;

import java.time.LocalDateTime;

// workMinutes: 실근무 시간(분) = 근무 길이 - 휴게시간
public record ScheduleResponse(Long scheduleId, Long memberId, String memberName,
                               LocalDateTime startAt, LocalDateTime endAt, int breakMinutes, long workMinutes) {

    public static ScheduleResponse from(WorkSchedule schedule) {
        return new ScheduleResponse(schedule.getId(), schedule.getMember().getId(),
                schedule.getMember().getUser().getName(), schedule.getStartAt(), schedule.getEndAt(),
                schedule.getBreakMinutes(), schedule.workMinutes());
    }
}
