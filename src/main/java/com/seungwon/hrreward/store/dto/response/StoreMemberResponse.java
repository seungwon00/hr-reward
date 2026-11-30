package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;

import java.time.LocalDateTime;

public record StoreMemberResponse(Long memberId, Long userId, String name, StoreRole role,
                                  StoreMemberStatus status, LocalDateTime createdAt, LocalDateTime approvedAt) {

    public static StoreMemberResponse from(StoreMember member) {
        return new StoreMemberResponse(member.getId(), member.getUser().getId(), member.getUser().getName(),
                member.getRole(), member.getStatus(), member.getCreatedAt(), member.getApprovedAt());
    }
}
