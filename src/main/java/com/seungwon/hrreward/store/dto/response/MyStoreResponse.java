package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;

/**
 * @param pendingCount 승인 대기 인원. 승인된 MANAGER 이상에게만 값이 있고 그 외는 null
 * @param memberCount  근무 중(ACTIVE) 인원, 본인 포함. pendingCount와 같은 조건
 */
public record MyStoreResponse(Long storeId, String name, StoreRole role, StoreMemberStatus status,
                              Integer pendingCount, Integer memberCount) {

    public static MyStoreResponse of(StoreMember member, Integer pendingCount, Integer memberCount) {
        return new MyStoreResponse(member.getStore().getId(), member.getStore().getName(),
                member.getRole(), member.getStatus(), pendingCount, memberCount);
    }
}
