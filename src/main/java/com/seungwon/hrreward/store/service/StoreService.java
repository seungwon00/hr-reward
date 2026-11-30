package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreStatus;
import com.seungwon.hrreward.store.dto.request.StoreCreateRequest;
import com.seungwon.hrreward.store.dto.response.MyStoreResponse;
import com.seungwon.hrreward.store.dto.response.StoreCreateResponse;
import com.seungwon.hrreward.store.repository.StoreMemberRepository;
import com.seungwon.hrreward.store.repository.StoreRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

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
        return storeMemberRepository.findByUserWithStore(userId, VISIBLE_STATUSES, StoreStatus.ACTIVE).stream()
                .map(MyStoreResponse::from)
                .toList();
    }
}
