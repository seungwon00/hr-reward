package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.ratelimit.FailureAttempt;
import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreInvitation;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberLeftEvent;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.domain.StoreStatus;
import com.seungwon.hrreward.store.dto.response.StoreJoinResponse;
import com.seungwon.hrreward.store.dto.response.StoreMemberResponse;
import com.seungwon.hrreward.store.repository.StoreInvitationRepository;
import com.seungwon.hrreward.store.repository.StoreMemberRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StoreMemberService {

    private final StoreMemberRepository memberRepository;
    private final StoreInvitationRepository invitationRepository;
    private final UserService userService;
    private final ApplicationEventPublisher eventPublisher;
    private final RateLimiter rateLimiter;

    /**
     * 초대 코드로 가입 신청. 항상 EMPLOYEE·PENDING.
     * 초대 행을 비관적 락으로 잡아 usedCount 증가를 직렬화한다 (조건부 UPDATE와의 비교는 PR 참고).
     * 어느 단계에서 실패해도 트랜잭션 전체가 롤백되므로 usedCount도 증가하지 않는다.
     */
    /**
     * 초대 코드 무작위 대입 제한(#12): 없는 코드(I004)만 사용자별·IP별로 센다.
     * 만료·폐기·소진(I001~I003), 이미 소속(M004) 같은 실패는 실제로 있는 코드라 세지 않는다
     */
    @Transactional
    public StoreJoinResponse join(Long userId, String code, String clientIp) {
        // 학생 계정은 매장에 소속될 수 없다 (필터도 막는다). 코드를 확인하기 전에 거부해 실패 횟수도 세지 않는다
        userService.requireStandard(userId);
        FailureAttempt attempt = rateLimiter.beginFailureAttempt(
                new Limit(RateLimitPolicy.STORE_JOIN_FAILURE_USER, String.valueOf(userId)),
                new Limit(RateLimitPolicy.STORE_JOIN_FAILURE_IP, clientIp));
        try {
            StoreJoinResponse response = applyWithCode(userId, code);
            attempt.succeeded();
            return response;
        } catch (BusinessException e) {
            if (e.getErrorCode() != ErrorCode.INVITATION_NOT_FOUND) {
                attempt.notCounted();
            }
            throw e;
        } catch (RuntimeException e) {
            attempt.notCounted();
            throw e;
        }
    }

    private StoreJoinResponse applyWithCode(Long userId, String code) {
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

    // 관리자가 직원을 퇴사 처리. 대상 역할 제한은 도메인 규칙(resignBy)에서 확인한다.
    // READ COMMITTED: 퇴사 리스너(일정 삭제·열린 출근 정리·쿠폰 취소)가 직원 행 락을 기다리는 동안 커밋된
    // 대타 확정·일정 추가·출근을 락을 얻은 뒤 보아야 한다. RR이면 락 전 첫 조회의 스냅샷으로 읽어 놓친다 (#50)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StoreMemberResponse resign(Long storeId, Long memberId, Long actorUserId) {
        StoreRole actorRole = memberRepository.findRole(storeId, actorUserId, StoreMemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(ErrorCode.FORBIDDEN));
        StoreMember member = findMember(storeId, memberId);
        member.resignBy(actorRole);
        eventPublisher.publishEvent(new StoreMemberLeftEvent(storeId, member.getId()));
        return StoreMemberResponse.from(member);
    }

    // 본인이 매장에서 나가기. ACTIVE 소속은 storeAuth가 이미 확인했다. 격리 수준은 resign과 같은 이유로 READ COMMITTED
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void leave(Long storeId, Long userId) {
        StoreMember member = memberRepository.findByStoreIdAndUserId(storeId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        member.resign();
        eventPublisher.publishEvent(new StoreMemberLeftEvent(storeId, member.getId()));
    }

    /**
     * 다른 도메인(근무 일정 등)이 직원에게 데이터를 붙이기 전에 호출. 행을 잠그고 ACTIVE인지 확인한다.
     * 잠금은 트랜잭션 끝까지 유지되어, 같은 직원에 대한 동시 등록(겹침 검사)과 퇴사 처리를 직렬화한다.
     * 다른 매장의 memberId면 404, 같은 매장이지만 ACTIVE가 아니면 409 M001.
     */
    @Transactional
    public StoreMember lockActiveMember(Long storeId, Long memberId) {
        StoreMember member = memberRepository.findByIdAndStoreIdForUpdate(memberId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.getStatus() != StoreMemberStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS);
        }
        return member;
    }

    // 본인(userId)의 직원 행을 잠그고 ACTIVE인지 확인한다 (출퇴근)
    @Transactional
    public StoreMember lockActiveMemberOfUser(Long storeId, Long userId) {
        StoreMember member = memberRepository.findByStoreIdAndUserIdForUpdate(storeId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.getStatus() != StoreMemberStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS);
        }
        return member;
    }

    // 본인(userId)의 ACTIVE 직원 행 (잠그지 않음). storeAuth를 통과한 요청에서 쓴다
    public StoreMember getActiveMemberOfUser(Long storeId, Long userId) {
        return memberRepository.findByStoreIdAndUserId(storeId, userId)
                .filter(m -> m.getStatus() == StoreMemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    /**
     * 요청한 사람의 ACTIVE 직원 id와 역할. 엔티티를 읽지 않아서, 뒤에서 같은 직원 행을 잠그면 최신 상태로 읽힌다.
     * storeAuth를 통과한 요청에서 쓴다
     */
    public Actor getActor(Long storeId, Long userId) {
        return memberRepository.findIdAndRole(storeId, userId, StoreMemberStatus.ACTIVE)
                .map(m -> new Actor(m.getId(), m.getRole()))
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    public record Actor(Long memberId, StoreRole role) {
    }

    // 요청한 사람의 ACTIVE 직원 id와 역할. 없으면 빈 값
    public Optional<Actor> findActor(Long storeId, Long userId) {
        return memberRepository.findIdAndRole(storeId, userId, StoreMemberStatus.ACTIVE)
                .map(m -> new Actor(m.getId(), m.getRole()));
    }

    // 퇴사(LEFT)한 본인의 직원 id (본인 임금명세서 조회용). 없으면 404
    public Long getFormerMemberId(Long storeId, Long userId) {
        return memberRepository.findIdAndRole(storeId, userId, StoreMemberStatus.LEFT)
                .map(StoreMemberRepository.IdAndRole::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    // 이 매장 소속 직원(상태 무관). 다른 매장의 memberId면 404
    public StoreMember getMember(Long storeId, Long memberId) {
        return findMember(storeId, memberId);
    }

    // 이 매장 소속 직원들(상태 무관). 다른 매장의 id는 결과에서 빠진다
    public List<StoreMember> findMembers(Long storeId, Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return List.of();
        }
        return memberRepository.findAllByIdInAndStoreId(memberIds, storeId);
    }

    // 여러 직원을 한 번에 잠글 때는 id 순서로 잠가 교착을 피한다. 반환 목록은 이 매장 소속만, id 오름차순
    @Transactional
    public List<StoreMember> lockMembers(Long storeId, Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return List.of();
        }
        return memberRepository.findAllByIdInAndStoreIdForUpdate(memberIds, storeId);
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
