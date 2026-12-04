package com.seungwon.hrreward.attendance.dto.request;

import com.seungwon.hrreward.attendance.domain.CorrectionDraft;
import com.seungwon.hrreward.attendance.domain.CorrectionReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

// 기록 수정: 출근·퇴근 시각은 둘 다 필수. 사유(빠른 선택·메모)는 선택
public record RecordCorrectionRequest(
        @NotNull LocalDateTime clockInAt,
        @NotNull LocalDateTime clockOutAt,
        CorrectionReason reasonCode,
        @Size(max = 200) String reasonText
) {

    public CorrectionDraft toDraft() {
        return new CorrectionDraft(clockInAt, clockOutAt, reasonCode, reasonText);
    }
}
