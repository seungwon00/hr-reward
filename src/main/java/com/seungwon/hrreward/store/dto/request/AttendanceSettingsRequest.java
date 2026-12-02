package com.seungwon.hrreward.store.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// 지각·조퇴 허용 시간(분)
public record AttendanceSettingsRequest(
        @NotNull @Min(0) @Max(60)
        Integer lateGraceMinutes,
        @NotNull @Min(0) @Max(60)
        Integer earlyLeaveGraceMinutes
) {
}
