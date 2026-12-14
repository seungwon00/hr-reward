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

    /**
     * 본인 임금명세서 조회 전용: 지금 ACTIVE 직원이거나 퇴사(LEFT)한 직원. 퇴사 후에 마지막 달 급여를 받는 경우가 많아
     * 법정 명세서를 계속 볼 수 있게 한다. 다른 매장 API에는 쓰지 않는다 (퇴사자는 hasRole이 false)
     */
    public boolean isCurrentOrFormerMember(Long storeId) {
        Long userId = currentUserId();
        if (userId == null || storeId == null) {
            return false;
        }
        return storeMemberRepository.findRole(storeId, userId, StoreMemberStatus.ACTIVE).isPresent()
                || storeMemberRepository.findRole(storeId, userId, StoreMemberStatus.LEFT).isPresent();
    }

    private static Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof Long userId ? userId : null;
    }
}
