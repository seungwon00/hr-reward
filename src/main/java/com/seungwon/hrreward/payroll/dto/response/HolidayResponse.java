package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.HolidayKind;
import com.seungwon.hrreward.payroll.domain.PublicHoliday;

import java.time.LocalDate;

public record HolidayResponse(LocalDate date, String name, boolean substitute) {

    public static HolidayResponse from(PublicHoliday holiday) {
        return new HolidayResponse(holiday.getHolidayDate(), holiday.getName(),
                holiday.getKind() == HolidayKind.SUBSTITUTE);
    }
}
