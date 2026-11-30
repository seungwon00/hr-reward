package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;

public record MyStoreResponse(Long storeId, String name, StoreRole role, StoreMemberStatus status) {

    public static MyStoreResponse from(StoreMember member) {
        return new MyStoreResponse(member.getStore().getId(), member.getStore().getName(),
                member.getRole(), member.getStatus());
    }
}
