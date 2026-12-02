package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreStatus;
import com.seungwon.hrreward.store.dto.request.AttendanceSettingsRequest;
import com.seungwon.hrreward.store.dto.request.StoreCreateRequest;
import com.seungwon.hrreward.store.dto.response.AttendanceSettingsResponse;
import com.seungwon.hrreward.store.dto.response.MyStoreResponse;
import com.seungwon.hrreward.store.dto.response.StoreCreateResponse;
import com.seungwon.hrreward.store.repository.StoreMemberRepository;
import com.seungwon.hrreward.store.repository.StoreMemberRepository.StatusCount;
import com.seungwon.hrreward.store.repository.StoreRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StoreService {

    // 매장 선택 화면: 승인된 매장과 승인 대기 중인 매장
    private static final List<StoreMemberStatus> VISIBLE_STATUSES =
            List.of(StoreMemberStatus.ACTIVE, StoreMemberStatus.PENDING);

    private final StoreRepository storeRepository;
    private final StoreMemberRepository storeMemberRepository;
    private final UserService userService;

    @Transactional
    public StoreCreateResponse create(Long userId, StoreCreateRequest request) {
        Store store = storeRepository.save(
                Store.create(request.name(), request.businessNumber(), request.address(), request.phone()));
        StoreMember owner = storeMemberRepository.save(
                StoreMember.createOwner(store, userService.getReference(userId), LocalDateTime.now()));
        return StoreCreateResponse.from(owner);
    }

    public List<MyStoreResponse> getMyStores(Long userId) {
        List<StoreMember> memberships =
                storeMemberRepository.findByUserWithStore(userId, VISIBLE_STATUSES, StoreStatus.ACTIVE);

        // 인원 수는 관리 권한이 있는 매장에만 내려준다 (storeAuth의 MANAGER 조건과 같음)
        List<Long> managedStoreIds = memberships.stream()
                .filter(StoreService::canManage)
                .map(m -> m.getStore().getId())
                .toList();
        Map<Long, Map<StoreMemberStatus, Long>> counts = managedStoreIds.isEmpty()
                ? Map.of()
                : storeMemberRepository.countByStoreAndStatus(managedStoreIds, VISIBLE_STATUSES).stream()
                .collect(Collectors.groupingBy(StatusCount::getStoreId,
                        Collectors.toMap(StatusCount::getStatus, StatusCount::getCount)));

        return memberships.stream()
                .map(m -> {
                    if (!canManage(m)) {
                        return MyStoreResponse.of(m, null, null);
                    }
                    Map<StoreMemberStatus, Long> byStatus = counts.getOrDefault(m.getStore().getId(), Map.of());
                    return MyStoreResponse.of(m,
                            byStatus.getOrDefault(StoreMemberStatus.PENDING, 0L).intValue(),
                            byStatus.getOrDefault(StoreMemberStatus.ACTIVE, 0L).intValue());
                })
                .toList();
    }

    // 근태 판정(지각·조퇴)에 쓰는 매장 설정. storeAuth를 통과한 요청에서만 불린다
    public AttendanceSettingsResponse getAttendanceSettings(Long storeId) {
        return AttendanceSettingsResponse.from(getStore(storeId));
    }

    @Transactional
    public AttendanceSettingsResponse changeAttendanceSettings(Long storeId, AttendanceSettingsRequest request) {
        Store store = getStore(storeId);
        store.changeAttendanceGrace(request.lateGraceMinutes(), request.earlyLeaveGraceMinutes());
        return AttendanceSettingsResponse.from(store);
    }

    private Store getStore(Long storeId) {
        return storeRepository.findById(storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private static boolean canManage(StoreMember member) {
        return member.getStatus() == StoreMemberStatus.ACTIVE && member.getRole().isAtLeast(StoreRole.MANAGER);
    }
}
