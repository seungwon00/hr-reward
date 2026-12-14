package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.DeductionType;
import com.seungwon.hrreward.payroll.domain.MemberPayProfile;

import java.time.DayOfWeek;

public record PayProfileResponse(Long memberId, DeductionType deductionType, DayOfWeek weeklyHoliday) {

    public static PayProfileResponse from(MemberPayProfile profile) {
        return new PayProfileResponse(profile.getStoreMemberId(), profile.getDeductionType(), profile.getWeeklyHoliday());
    }
}
