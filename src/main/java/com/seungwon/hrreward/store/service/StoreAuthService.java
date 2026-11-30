package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.repository.StoreMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")} 에서 사용하는 매장 권한 검사.
 * 로그인 사용자가 해당 매장의 ACTIVE 직원이고 역할이 요구 수준 이상일 때만 true.
 * 매장이 없거나, 소속이 아니거나, 승인 전(PENDING)이면 모두 false(403)라 매장 존재 여부가 드러나지 않는다.
 */
@Service("storeAuth")
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StoreAuthService {

    private final StoreMemberRepository storeMemberRepository;

    public boolean hasRole(Long storeId, String requiredRole) {
        Long userId = currentUserId();
        if (userId == null || storeId == null) {
            return false;
        }
        StoreRole required = StoreRole.valueOf(requiredRole);
        return storeMemberRepository.findRole(storeId, userId, StoreMemberStatus.ACTIVE)
                .map(role -> role.isAtLeast(required))
                .orElse(false);
    }

    private static Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof Long userId ? userId : null;
    }
}
