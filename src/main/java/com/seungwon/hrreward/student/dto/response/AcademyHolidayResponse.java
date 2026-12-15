package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.AcademyHoliday;

import java.time.LocalDate;

// classId가 null이면 학원 전체 휴원
public record AcademyHolidayResponse(Long holidayId, LocalDate date, Long classId, String className, String reason) {

    public static AcademyHolidayResponse from(AcademyHoliday holiday) {
        var academyClass = holiday.getAcademyClass();
        return new AcademyHolidayResponse(holiday.getId(), holiday.getHolidayDate(),
                academyClass == null ? null : academyClass.getId(),
                academyClass == null ? null : academyClass.getName(), holiday.getReason());
    }
}
