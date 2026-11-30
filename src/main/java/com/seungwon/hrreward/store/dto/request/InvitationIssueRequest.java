package com.seungwon.hrreward.store.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record InvitationIssueRequest(
        // null이면 무제한
        @Min(1) @Max(1000)
        Integer maxUses,

        // null이면 기본 7일
        @Min(1) @Max(30)
        Integer expiresInDays
) {

    private static final int DEFAULT_EXPIRES_IN_DAYS = 7;

    public int expiresInDaysOrDefault() {
        return expiresInDays != null ? expiresInDays : DEFAULT_EXPIRES_IN_DAYS;
    }
}
