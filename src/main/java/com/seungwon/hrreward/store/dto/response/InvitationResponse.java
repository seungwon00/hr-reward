package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.StoreInvitation;

import java.time.LocalDateTime;

public record InvitationResponse(String code, Integer maxUses, int usedCount, LocalDateTime expiresAt) {

    public static InvitationResponse from(StoreInvitation invitation) {
        return new InvitationResponse(invitation.getCode(), invitation.getMaxUses(),
                invitation.getUsedCount(), invitation.getExpiresAt());
    }
}
