package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreType;

public record StoreCreateResponse(Long storeId, String name, StoreType type, StoreRole role) {

    public static StoreCreateResponse from(StoreMember owner) {
        return new StoreCreateResponse(owner.getStore().getId(), owner.getStore().getName(), owner.getStore().getType(),
                owner.getRole());
    }
}
