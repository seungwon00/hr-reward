package com.seungwon.hrreward.store.dto.request;

import com.seungwon.hrreward.store.domain.AttendanceCorrectionMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// 지각·조퇴 허용 시간(분)과 출퇴근 기록 수정 방식. correctionMode를 빼면 지금 설정을 유지한다
public record AttendanceSettingsRequest(
        @NotNull @Min(0) @Max(60)
        Integer lateGraceMinutes,
        @NotNull @Min(0) @Max(60)
        Integer earlyLeaveGraceMinutes,
        AttendanceCorrectionMode correctionMode
) {
}
