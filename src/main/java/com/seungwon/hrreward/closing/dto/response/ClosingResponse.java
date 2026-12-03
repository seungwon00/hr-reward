package com.seungwon.hrreward.closing.dto.response;

import com.seungwon.hrreward.closing.domain.AttendanceClosing;

import java.time.LocalDateTime;

// 마감 1건 (이력 한 줄). 취소되지 않았으면 cancelled* 는 null
public record ClosingResponse(Long closingId, String closedByName, LocalDateTime closedAt,
                              String cancelledByName, LocalDateTime cancelledAt) {

    public static ClosingResponse from(AttendanceClosing closing) {
        return new ClosingResponse(
                closing.getId(),
                closing.getClosedBy().getName(),
                closing.getClosedAt(),
                closing.getCancelledBy() != null ? closing.getCancelledBy().getName() : null,
                closing.getCancelledAt());
    }
}
