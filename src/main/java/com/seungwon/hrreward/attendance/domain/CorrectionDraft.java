package com.seungwon.hrreward.attendance.domain;

import java.time.LocalDateTime;

/** 고치거나 추가할 출퇴근 시각과 사유. 사유는 둘 다 없어도 된다 */
public record CorrectionDraft(LocalDateTime clockInAt, LocalDateTime clockOutAt,
                              CorrectionReason reasonCode, String reasonText) {

    public CorrectionDraft {
        if (reasonText != null) {
            reasonText = reasonText.isBlank() ? null : reasonText.strip();
        }
    }
}
