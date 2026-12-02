package com.seungwon.hrreward.schedule.dto.response;

import com.seungwon.hrreward.schedule.domain.WorkSchedule;

import java.time.LocalDateTime;

public record ScheduleResponse(Long scheduleId, Long memberId, String memberName,
                               LocalDateTime startAt, LocalDateTime endAt) {

    public static ScheduleResponse from(WorkSchedule schedule) {
        return new ScheduleResponse(schedule.getId(), schedule.getMember().getId(),
                schedule.getMember().getUser().getName(), schedule.getStartAt(), schedule.getEndAt());
    }
}
