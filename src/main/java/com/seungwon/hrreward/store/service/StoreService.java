package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreStatus;
import com.seungwon.hrreward.store.domain.StoreType;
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
    private final AvailableCouponCounter couponCounter;

    // 이메일 인증 전 사용자는 SecurityConfig에서 이미 막힌다 (403 A008)
    @Transactional
    public StoreCreateResponse create(Long userId, StoreCreateRequest request) {
        Store store = storeRepository.save(
                Store.create(request.name(), request.typeOrDefault(), request.businessNumber(),
                        request.address(), request.phone()));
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

        // 사용 가능 쿠폰 수: 승인된 소속 전체를 한 번의 GROUP BY로 센다
        List<Long> activeMemberIds = memberships.stream()
                .filter(m -> m.getStatus() == StoreMemberStatus.ACTIVE)
                .map(StoreMember::getId)
                .toList();
        Map<Long, Integer> coupons = couponCounter.countAvailable(activeMemberIds);

        return memberships.stream()
                .map(m -> {
                    Integer couponCount = m.getStatus() == StoreMemberStatus.ACTIVE
                            ? coupons.getOrDefault(m.getId(), 0)
                            : null;
                    if (!canManage(m)) {
                        return MyStoreResponse.of(m, null, null, couponCount);
                    }
                    Map<StoreMemberStatus, Long> byStatus = counts.getOrDefault(m.getStore().getId(), Map.of());
                    return MyStoreResponse.of(m,
                            byStatus.getOrDefault(StoreMemberStatus.PENDING, 0L).intValue(),
                            // 본인(관리자, ACTIVE)은 빼고 센다
                            (int) Math.max(0, byStatus.getOrDefault(StoreMemberStatus.ACTIVE, 0L) - 1),
                            couponCount);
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
        if (request.correctionMode() != null) {
            store.changeAttendanceCorrectionMode(request.correctionMode());
        }
        return AttendanceSettingsResponse.from(store);
    }

    /**
     * 근태 마감과 근무 데이터 쓰기를 직렬화하는 매장 행 락. 락 순서는 항상 매장 → 직원 행이다.
     * 마감·취소는 배타(X) 락, 일정 변경·출근은 공유(S) 락을 트랜잭션의 첫 조회로 잡는다.
     * 첫 조회여야 이후 일반 조회(REPEATABLE READ 스냅샷)가 락을 기다리는 동안 커밋된 마감·일정을 본다.
     */
    @Transactional
    public Store lockForUpdate(Long storeId) {
        return storeRepository.findByIdForUpdate(storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    @Transactional
    public Store lockForShare(Long storeId) {
        return storeRepository.findByIdForShare(storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    /**
     * 학원 전용 기능의 입구. 학원(ACADEMY)이 아니면 기능 존재를 드러내지 않도록 404(E008).
     * storeAuth를 통과한 storeId에만 쓴다
     */
    public Store requireAcademy(Long storeId) {
        Store store = getStore(storeId);
        if (store.getType() != StoreType.ACADEMY) {
            throw new BusinessException(ErrorCode.ACADEMY_ONLY);
        }
        return store;
    }

    // 매장을 만든 해 (연간 달력의 ◀ 끝 연도). storeAuth를 통과한 storeId에만 쓴다
    public int getCreatedYear(Long storeId) {
        return getStore(storeId).getCreatedAt().getYear();
    }

    // 다른 도메인에서 연관관계를 걸 때 사용. storeAuth를 통과한 storeId(존재 보장)에만 사용한다
    public Store getReference(Long storeId) {
        return storeRepository.getReferenceById(storeId);
    }

    private Store getStore(Long storeId) {
        return storeRepository.findById(storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND));
    }

    private static boolean canManage(StoreMember member) {
        return member.getStatus() == StoreMemberStatus.ACTIVE && member.getRole().isAtLeast(StoreRole.MANAGER);
    }
}
