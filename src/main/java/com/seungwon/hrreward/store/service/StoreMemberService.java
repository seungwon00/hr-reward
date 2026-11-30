package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreInvitation;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreStatus;
import com.seungwon.hrreward.store.dto.response.StoreJoinResponse;
import com.seungwon.hrreward.store.dto.response.StoreMemberResponse;
import com.seungwon.hrreward.store.repository.StoreInvitationRepository;
import com.seungwon.hrreward.store.repository.StoreMemberRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StoreMemberService {

    private final StoreMemberRepository memberRepository;
    private final StoreInvitationRepository invitationRepository;
    private final UserService userService;

    /**
     * 초대 코드로 가입 신청. 항상 EMPLOYEE·PENDING.
     * 초대 행을 비관적 락으로 잡아 usedCount 증가를 직렬화한다 (조건부 UPDATE와의 비교는 PR 참고).
     * 어느 단계에서 실패해도 트랜잭션 전체가 롤백되므로 usedCount도 증가하지 않는다.
     */
    @Transactional
    public StoreJoinResponse join(Long userId, String code) {
        StoreInvitation invitation = invitationRepository.findByCodeForUpdate(code)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_FOUND));
        Store store = invitation.getStore();
        if (store.getStatus() == StoreStatus.CLOSED) {
            throw new BusinessException(ErrorCode.STORE_CLOSED);
        }

        Optional<StoreMember> existing = memberRepository.findByStoreIdAndUserId(store.getId(), userId);
        if (existing.isPresent() && isPendingOrActive(existing.get())) {
            throw new BusinessException(ErrorCode.ALREADY_STORE_MEMBER);
        }

        invitation.use(LocalDateTime.now());

        // 거절·퇴사 이력이 있으면 UNIQUE(store_id, user_id) 때문에 기존 행을 재사용한다
        StoreMember member = existing.map(previous -> {
            previous.reapply();
            return previous;
        }).orElseGet(() -> StoreMember.apply(store, userService.getReference(userId)));
        try {
            memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ALREADY_STORE_MEMBER);
        }
        return StoreJoinResponse.from(member);
    }

    public List<StoreMemberResponse> getMembers(Long storeId, StoreMemberStatus status) {
        return memberRepository.findByStoreWithUser(storeId, status).stream()
                .map(StoreMemberResponse::from)
                .toList();
    }

    @Transactional
    public StoreMemberResponse approve(Long storeId, Long memberId) {
        StoreMember member = findMember(storeId, memberId);
        member.approve(LocalDateTime.now());
        return StoreMemberResponse.from(member);
    }

    @Transactional
    public StoreMemberResponse reject(Long storeId, Long memberId) {
        StoreMember member = findMember(storeId, memberId);
        member.reject();
        return StoreMemberResponse.from(member);
    }

    @Transactional
    public StoreMemberResponse changeRole(Long storeId, Long memberId, StoreRole role) {
        StoreMember member = findMember(storeId, memberId);
        member.changeRole(role);
        return StoreMemberResponse.from(member);
    }

    // 관리자가 직원을 퇴사 처리. 대상 역할 제한은 도메인 규칙(resignBy)에서 확인한다
    @Transactional
    public StoreMemberResponse resign(Long storeId, Long memberId, Long actorUserId) {
        StoreRole actorRole = memberRepository.findRole(storeId, actorUserId, StoreMemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN));
        StoreMember member = findMember(storeId, memberId);
        member.resignBy(actorRole);
        return StoreMemberResponse.from(member);
    }

    // 본인이 매장에서 나가기. ACTIVE 소속은 storeAuth가 이미 확인했다
    @Transactional
    public void leave(Long storeId, Long userId) {
        memberRepository.findByStoreIdAndUserId(storeId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND))
                .resign();
    }

    // 다른 매장의 memberId면 존재 여부를 드러내지 않도록 404
    private StoreMember findMember(Long storeId, Long memberId) {
        return memberRepository.findByIdAndStoreId(memberId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private static boolean isPendingOrActive(StoreMember member) {
        return member.getStatus() == StoreMemberStatus.PENDING || member.getStatus() == StoreMemberStatus.ACTIVE;
    }
}
