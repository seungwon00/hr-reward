package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AcademySettingsRequest(
        @NotNull @Min(0) @Max(30)
        Integer studentLateGraceMinutes,

        @NotNull @Min(0) @Max(30)
        Integer studentEarlyLeaveGraceMinutes,

        // 4 또는 6 (도메인에서 확인)
        @NotNull
        Integer pinLength,

        @NotNull
        Boolean kioskShowPoints,

        @NotNull @Min(30) @Max(1825)
        Integer retentionDaysAfterLeave
) {
}
