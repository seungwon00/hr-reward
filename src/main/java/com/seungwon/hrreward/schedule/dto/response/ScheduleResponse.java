package com.seungwon.hrreward.schedule.dto.response;

import com.seungwon.hrreward.schedule.domain.WorkSchedule;

import java.time.LocalDateTime;

// workMinutes: 실근무 시간(분) = 근무 길이 - 휴게시간. swap: 대타 구하는 중이거나 대타로 받은 근무면 그 요청, 아니면 null
public record ScheduleResponse(Long scheduleId, Long memberId, String memberName,
                               LocalDateTime startAt, LocalDateTime endAt, int breakMinutes, long workMinutes,
                               ScheduleSwapResponse swap) {

    public static ScheduleResponse from(WorkSchedule schedule, ScheduleSwapResponse swap) {
        return new ScheduleResponse(schedule.getId(), schedule.getMember().getId(),
                schedule.getMember().getUser().getName(), schedule.getStartAt(), schedule.getEndAt(),
                schedule.getBreakMinutes(), schedule.workMinutes(), swap);
    }
}
