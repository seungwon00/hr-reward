package com.seungwon.hrreward.attendance.dto.request;

import com.seungwon.hrreward.attendance.domain.CorrectionDraft;
import com.seungwon.hrreward.attendance.domain.CorrectionReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * 기록 추가 (출근 버튼을 깜빡한 지난 근무).
 * memberId를 빼면 본인. scheduleId를 주면 그 일정에 연결하고, 빼면 일정 외 근무
 */
public record RecordAddRequest(
        Long memberId,
        Long scheduleId,
        @NotNull LocalDateTime clockInAt,
        @NotNull LocalDateTime clockOutAt,
        CorrectionReason reasonCode,
        @Size(max = 200) String reasonText
) {

    public CorrectionDraft toDraft() {
        return new CorrectionDraft(clockInAt, clockOutAt, reasonCode, reasonText);
    }
}
