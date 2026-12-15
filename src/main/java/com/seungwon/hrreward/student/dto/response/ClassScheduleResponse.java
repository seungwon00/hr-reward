package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.ClassSchedule;

import java.time.LocalDate;
import java.time.LocalTime;

public record ClassScheduleResponse(Long scheduleId, int dayOfWeek, LocalTime startTime, LocalTime endTime,
                                    LocalDate validFrom, LocalDate validTo) {

    public static ClassScheduleResponse from(ClassSchedule schedule) {
        return new ClassScheduleResponse(schedule.getId(), schedule.getDayOfWeek(), schedule.getStartTime(),
                schedule.getEndTime(), schedule.getValidFrom(), schedule.getValidTo());
    }
}
