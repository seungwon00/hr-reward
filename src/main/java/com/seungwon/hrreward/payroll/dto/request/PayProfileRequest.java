package com.seungwon.hrreward.payroll.dto.request;

import com.seungwon.hrreward.payroll.domain.DeductionType;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;

// 직원 급여 설정: 공제 방식, 주휴일 요일(비우면 지정 안 함)
public record PayProfileRequest(
        @NotNull
        DeductionType deductionType,
        DayOfWeek weeklyHoliday
) {
}
