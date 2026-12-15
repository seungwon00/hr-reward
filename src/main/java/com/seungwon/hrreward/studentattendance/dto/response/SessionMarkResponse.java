package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.studentattendance.domain.SessionMarkType;
import com.seungwon.hrreward.studentattendance.domain.StudentSessionMark;

import java.time.LocalDate;

public record SessionMarkResponse(Long markId, Long studentId, Long scheduleId, LocalDate date, SessionMarkType type,
                                  String memo) {

    public static SessionMarkResponse from(StudentSessionMark mark) {
        return new SessionMarkResponse(mark.getId(), mark.getStudent().getId(), mark.getClassSchedule().getId(),
                mark.getSessionDate(), mark.getType(), mark.getMemo());
    }
}
