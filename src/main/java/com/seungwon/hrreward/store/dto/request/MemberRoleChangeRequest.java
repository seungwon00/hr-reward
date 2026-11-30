package com.seungwon.hrreward.store.dto.request;

import com.seungwon.hrreward.store.domain.StoreRole;
import jakarta.validation.constraints.NotNull;

public record MemberRoleChangeRequest(
        // OWNER는 도메인 규칙(changeRole)에서 거부한다
        @NotNull
        StoreRole role
) {
}
