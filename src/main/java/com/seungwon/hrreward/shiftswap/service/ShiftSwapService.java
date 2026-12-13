package com.seungwon.hrreward.shiftswap.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.schedule.service.ScheduleService;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapRequest;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus;
import com.seungwon.hrreward.shiftswap.domain.WeeklyWorkLimits;
import com.seungwon.hrreward.shiftswap.dto.response.OpenSwapResponse;
import com.seungwon.hrreward.shiftswap.dto.response.OpenSwapResponse.BlockReason;
import com.seungwon.hrreward.shiftswap.dto.response.SwapResponse;
import com.seungwon.hrreward.shiftswap.dto.response.TakePreviewResponse;
import com.seungwon.hrreward.shiftswap.dto.response.TakenSwapResponse;
import com.seungwon.hrreward.shiftswap.repository.ShiftSwapRequestRepository;
import com.seungwon.hrreward.shiftswap.repository.ShiftSwapRequestRepository.LockKeys;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreMemberService.Actor;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;

/**
 * 대타 구하기 (docs/design/shift-swap.md).
 * 요청의 모든 상태 전이는 그 일정의 현재 담당자 행 락 안에서 일어난다: 올리기·취소는 현재 담당자, 받기는 원래 담당자 + 받는 사람,
 * 되돌리기는 받은 사람 + 원래 담당자. 일정 수정·삭제·출근도 같은 담당자 행을 잠그므로 같은 일정에 대한 쓰기가 모두 한 줄로 선다.
 * 순서는 일정 쓰기와 같다: 매장 공유 락 → 직원 행(id 순) → 요청·일정을 이때 처음 엔티티로 읽어 검증.
 * 잠그기 전에는 잠글 id만 읽는다 (엔티티를 미리 읽으면 영속성 컨텍스트에 남아 락을 얻은 뒤에도 옛 값이 보인다).
 * 쓰기는 READ COMMITTED: 락을 기다리는 동안 커밋된 받기·일정 추가를 락을 얻은 뒤 본다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ShiftSwapService {

    // 내역 조회 기간: 근무표와 같이 최대 42일
    static final int MAX_PERIOD_DAYS = 42;

    private final ShiftSwapRequestRepository requestRepository;
    private final ScheduleService scheduleService;
    private final StoreMemberService storeMemberService;
    private final StoreService storeService;
    private final UserService userService;
    private final Clock clock;

    /** 올리기: 직원은 자기 근무만(남의 근무는 존재를 숨겨 404), OWNER·MANAGER는 매장의 아무 근무나 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SwapResponse open(Long storeId, Long scheduleId, Long userId) {
        storeService.lockForShare(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        Actor actor = storeMemberService.getActor(storeId, userId);
        Long assigneeId = scheduleService.getMemberId(storeId, scheduleId);
        if (!isManager(actor) && !assigneeId.equals(actor.memberId())) {
            throw new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND);
        }
        storeMemberService.lockMembers(storeId, List.of(assigneeId));
        WorkSchedule schedule = scheduleService.getLockedSchedule(storeId, scheduleId, assigneeId);
        scheduleService.requireSwappable(schedule, now);
        if (requestRepository.existsByScheduleIdAndStatus(scheduleId, ShiftSwapStatus.OPEN)) {
            throw new BusinessException(ErrorCode.SWAP_ALREADY_OPEN);
        }
        ShiftSwapRequest request = ShiftSwapRequest.open(schedule, userService.getReference(userId), now);
        try {
            requestRepository.saveAndFlush(request);
        } catch (DataIntegrityViolationException e) {
            // 담당자 행 락으로 막히지만, 일정당 열린 요청 1개 UNIQUE가 마지막 방어선
            throw new BusinessException(ErrorCode.SWAP_ALREADY_OPEN);
        }
        return SwapResponse.of(request, now);
    }

    /** 받을 수 있는 대타: 시작 전 열린 요청. 내 근무·겹치는 근무도 보여 주되 받기는 막는다 */
    public List<OpenSwapResponse> getOpen(Long storeId, Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        Long memberId = storeMemberService.getActor(storeId, userId).memberId();
        return requestRepository.findOpen(storeId, now).stream()
                .map(request -> OpenSwapResponse.of(request, blockReason(request, memberId)))
                .toList();
    }

    private BlockReason blockReason(ShiftSwapRequest request, Long memberId) {
        if (request.getOriginalMember().getId().equals(memberId)) {
            return BlockReason.OWN_SHIFT;
        }
        if (scheduleService.hasOverlap(memberId, request.getShiftStartAt(), request.getShiftEndAt())) {
            return BlockReason.OVERLAP;
        }
        return null;
    }

    /** 받기 전 확인: 받으면 그 주 근무 시간이 어떻게 되는지와 경고 (막지는 않는다) */
    public TakePreviewResponse previewTake(Long storeId, Long swapId, Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        Long memberId = storeMemberService.getActor(storeId, userId).memberId();
        ShiftSwapRequest request = findRequest(storeId, swapId);
        if (request.effectiveStatus(now) != ShiftSwapStatus.OPEN) {
            throw new BusinessException(request.getStatus() == ShiftSwapStatus.OPEN
                    ? ErrorCode.SWAP_SHIFT_STARTED : ErrorCode.SWAP_NOT_OPEN);
        }
        LocalDate weekStart = WeeklyWorkLimits.weekStartOf(request.getShiftStartAt().toLocalDate());
        long before = scheduleService.findSchedules(storeId, memberId,
                        weekStart.atStartOfDay(), weekStart.plusDays(7).atStartOfDay()).stream()
                .mapToLong(WorkSchedule::workMinutes)
                .sum();
        long after = before + request.shiftWorkMinutes();
        return new TakePreviewResponse(swapId, weekStart, before, after, WeeklyWorkLimits.warnings(before, after));
    }

    /**
     * 받기 (선착순). 여러 명이 동시에 눌러도 모두 원래 담당자 행 락에서 줄을 서고, 첫 사람이 확정하면
     * 뒤 사람은 락을 얻은 뒤 다시 읽은 상태가 TAKEN이라 W008. 받는 사람의 겹침 검사도 그 사람 행을 잠근 뒤에 한다
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SwapResponse take(Long storeId, Long swapId, Long userId) {
        storeService.lockForShare(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        Long takerId = storeMemberService.getActor(storeId, userId).memberId();
        Long originalId = findLockKeys(storeId, swapId).getOriginalMemberId();
        if (takerId.equals(originalId)) {
            throw new BusinessException(ErrorCode.SWAP_OWN_SHIFT);
        }
        List<StoreMember> locked = storeMemberService.lockMembers(storeId, List.of(originalId, takerId));
        StoreMember taker = activeMember(locked, takerId);

        ShiftSwapRequest request = findRequest(storeId, swapId);
        request.take(taker, now);
        WorkSchedule schedule = scheduleService.getLockedSchedule(storeId, request.getSchedule().getId(), originalId);
        scheduleService.requireSwappable(schedule, now);
        scheduleService.reassign(schedule, taker);
        return SwapResponse.of(request, now);
    }

    /** 취소: 아무도 안 받은 요청만. 올린 사람, 원래 담당자 본인, OWNER·MANAGER */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SwapResponse cancel(Long storeId, Long swapId, Long userId) {
        storeService.lockForShare(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        Actor actor = storeMemberService.getActor(storeId, userId);
        Long originalId = findLockKeys(storeId, swapId).getOriginalMemberId();
        storeMemberService.lockMembers(storeId, List.of(originalId));

        ShiftSwapRequest request = findRequest(storeId, swapId);
        if (!isManager(actor) && !request.isRequestedBy(userId) && !originalId.equals(actor.memberId())) {
            throw new BusinessException(ErrorCode.SWAP_CANCEL_FORBIDDEN);
        }
        request.cancel(userService.getReference(userId), now);
        return SwapResponse.of(request, now);
    }

    /**
     * 되돌리기 (OWNER·MANAGER): 확정된 대타를 근무 시작 전까지 원래 담당자에게 돌려준다.
     * 받은 사람이 다시 올려 다른 사람이 받았으면(일정의 현재 담당자가 이 요청의 받은 사람이 아님) W011
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SwapResponse revert(Long storeId, Long swapId, Long userId) {
        storeService.lockForShare(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        LockKeys keys = findLockKeys(storeId, swapId);
        if (keys.getTakerMemberId() == null) {
            throw new BusinessException(ErrorCode.SWAP_NOT_TAKEN);
        }
        List<StoreMember> locked = storeMemberService.lockMembers(storeId,
                List.of(keys.getOriginalMemberId(), keys.getTakerMemberId()));

        ShiftSwapRequest request = findRequest(storeId, swapId);
        request.revert(userService.getReference(userId), now);
        if (request.getSchedule() == null) {
            throw new BusinessException(ErrorCode.SWAP_NOT_TAKEN);
        }
        WorkSchedule schedule = scheduleService.getSchedule(storeId, request.getSchedule().getId());
        if (!schedule.getMember().getId().equals(keys.getTakerMemberId())) {
            throw new BusinessException(ErrorCode.SWAP_NOT_TAKEN);
        }
        scheduleService.requireSwappable(schedule, now);
        scheduleService.reassign(schedule, activeMember(locked, keys.getOriginalMemberId()));
        return SwapResponse.of(request, now);
    }

    /** 내 대타 내역: 내가 원래 담당자였거나, 받았거나, 올린 요청 (근무 시작일 기준 기간) */
    public List<SwapResponse> getMine(Long storeId, Long userId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        Long memberId = storeMemberService.getActor(storeId, userId).memberId();
        return history(storeId, memberId, userId, from, to);
    }

    /** 매장 대타 내역 (관리자) */
    public List<SwapResponse> getStoreHistory(Long storeId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        return history(storeId, null, null, from, to);
    }

    /** 마감 집계용: 일정들의 확정(TAKEN) 대타, 오래된 것부터 */
    public List<TakenSwapResponse> findTaken(Collection<Long> scheduleIds) {
        if (scheduleIds.isEmpty()) {
            return List.of();
        }
        return requestRepository.findTaken(scheduleIds);
    }

    /** 마감 화면: 근무 시작일이 기간 안인 확정·되돌린 대타 내역 (일정이 삭제된 것도 스냅샷 시간으로) */
    public List<SwapResponse> getTakenOrReverted(Long storeId, LocalDate from, LocalDate to) {
        return history(storeId, null, null, from, to).stream()
                .filter(s -> s.status() == ShiftSwapStatus.TAKEN || s.status() == ShiftSwapStatus.REVERTED)
                .toList();
    }

    /**
     * 마감 때 그 기간의 열린 요청을 EXPIRED로 확정한다 (마감 트랜잭션 안, 매장 배타 락이라 대타 쓰기와 겹치지 않는다).
     * 끝난 달만 마감되므로 그 기간 요청은 모두 시작이 지났다. shift_start_at <= now 조건은 규칙이 바뀌어도
     * 시작 전 요청을 만료시키지 않기 위한 안전장치
     */
    @Transactional
    public int expireOpen(Long storeId, LocalDate from, LocalDate to) {
        return requestRepository.expireOpen(storeId, from.atStartOfDay(), to.plusDays(1).atStartOfDay(),
                LocalDateTime.now(clock));
    }

    private List<SwapResponse> history(Long storeId, Long memberId, Long userId, LocalDate from, LocalDate to) {
        LocalDateTime now = LocalDateTime.now(clock);
        return requestRepository.findHistory(storeId, memberId, userId,
                        from.atStartOfDay(), to.plusDays(1).atStartOfDay()).stream()
                .map(request -> SwapResponse.of(request, now))
                .toList();
    }

    private static boolean isManager(Actor actor) {
        return actor.role().isAtLeast(StoreRole.MANAGER);
    }

    // lockMembers는 상태를 보지 않으므로 받는 사람·돌려받을 사람이 ACTIVE인지 여기서 확인한다
    private static StoreMember activeMember(List<StoreMember> locked, Long memberId) {
        StoreMember member = locked.stream()
                .filter(m -> m.getId().equals(memberId))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
        if (member.getStatus() != StoreMemberStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS);
        }
        return member;
    }

    // 다른 매장의 요청이면 존재 여부를 드러내지 않도록 404
    private LockKeys findLockKeys(Long storeId, Long swapId) {
        return requestRepository.findLockKeys(swapId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SWAP_NOT_FOUND));
    }

    private ShiftSwapRequest findRequest(Long storeId, Long swapId) {
        return requestRepository.findByIdAndStoreId(swapId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SWAP_NOT_FOUND));
    }

    private static void validatePeriod(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > MAX_PERIOD_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "조회 기간은 1~" + MAX_PERIOD_DAYS + "일이어야 합니다.");
        }
    }
}
