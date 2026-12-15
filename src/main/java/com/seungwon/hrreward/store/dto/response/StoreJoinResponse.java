package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreType;

public record StoreJoinResponse(Long storeId, String storeName, StoreType storeType, Long memberId, StoreRole role,
                                StoreMemberStatus status) {

    public static StoreJoinResponse from(StoreMember member) {
        return new StoreJoinResponse(member.getStore().getId(), member.getStore().getName(), member.getStore().getType(),
                member.getId(), member.getRole(), member.getStatus());
    }
}
