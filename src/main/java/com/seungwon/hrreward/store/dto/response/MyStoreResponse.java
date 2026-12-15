package com.seungwon.hrreward.store.dto.response;

import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreType;

/**
 * @param pendingCount 승인 대기 인원. 승인된 MANAGER 이상에게만 값이 있고 그 외는 null
 * @param memberCount  근무 중(ACTIVE) 인원, 본인 포함. pendingCount와 같은 조건
 * @param availableCouponCount 내가 받은 사용 가능 쿠폰 수. 승인된(ACTIVE) 소속에만 값이 있고 PENDING이면 null
 */
public record MyStoreResponse(Long storeId, String name, StoreType type, StoreRole role, StoreMemberStatus status,
                              Integer pendingCount, Integer memberCount, Integer availableCouponCount) {

    public static MyStoreResponse of(StoreMember member, Integer pendingCount, Integer memberCount,
                                     Integer availableCouponCount) {
        return new MyStoreResponse(member.getStore().getId(), member.getStore().getName(), member.getStore().getType(),
                member.getRole(), member.getStatus(), pendingCount, memberCount, availableCouponCount);
    }
}
