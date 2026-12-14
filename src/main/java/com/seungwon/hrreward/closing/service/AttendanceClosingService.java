package com.seungwon.hrreward.closing.service;

import com.seungwon.hrreward.attendance.domain.WorkStatus;
import com.seungwon.hrreward.attendance.dto.response.CorrectedRecordResponse;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.service.AttendanceCorrectionService;
import com.seungwon.hrreward.attendance.service.AttendanceService;
import com.seungwon.hrreward.closing.domain.AttendanceClosedEvent;
import com.seungwon.hrreward.closing.domain.AttendanceClosing;
import com.seungwon.hrreward.closing.domain.AttendanceClosingCancelledEvent;
import com.seungwon.hrreward.closing.domain.AttendanceClosingSummary;
import com.seungwon.hrreward.closing.domain.AttendanceTally;
import com.seungwon.hrreward.closing.dto.response.ClosedPeriodResponse;
import com.seungwon.hrreward.closing.dto.response.ClosingMonthResponse;
import com.seungwon.hrreward.closing.dto.response.ClosingResponse;
import com.seungwon.hrreward.closing.dto.response.MemberSummaryResponse;
import com.seungwon.hrreward.closing.repository.AttendanceClosingRepository;
import com.seungwon.hrreward.closing.repository.AttendanceClosingSummaryRepository;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.shiftswap.dto.response.SwapResponse;
import com.seungwon.hrreward.shiftswap.dto.response.TakenSwapResponse;
import com.seungwon.hrreward.shiftswap.service.ShiftSwapService;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 월 단위 근태 마감. 마감 시점의 직원별 요약을 스냅샷으로 저장하고, 마감된 기간의 일정 변경을 막는다.
 * 근무 귀속일은 근무 조회와 같다: 일정은 시작일, 일정 외 근무는 출근일.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttendanceClosingService {

    private final AttendanceClosingRepository closingRepository;
    private final AttendanceClosingSummaryRepository summaryRepository;
    private final AttendanceService attendanceService;
    private final AttendanceCorrectionService correctionService;
    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final UserService userService;
    private final ShiftSwapService shiftSwapService;
    private final ClosingRewardChecker rewardChecker;
    // payroll 구현이 시급 서비스를 거쳐 이 서비스에 의존하므로, 생성 순환을 피하려고 쓸 때 꺼낸다
    private final ObjectProvider<ClosingPayrollChecker> payrollCheckerProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    // 달력 자물쇠 표시용: 그 해와 겹치는 활성 마감
    public List<ClosedPeriodResponse> getClosedPeriods(Long storeId, int year) {
        return closingRepository.findActiveOverlapping(storeId, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
                .stream()
                .map(ClosedPeriodResponse::from)
                .toList();
    }

    // 급여 경고는 사장님에게만 (시급·인건비는 OWNER 전용, 매니저 화면에는 빈 목록)
    public ClosingMonthResponse getMonth(Long storeId, Long userId, YearMonth month) {
        boolean owner = storeMemberService.getActor(storeId, userId).role() == StoreRole.OWNER;
        return getMonth(storeId, month, owner);
    }

    private ClosingMonthResponse getMonth(Long storeId, YearMonth month, boolean includePayroll) {
        List<AttendanceClosing> history = closingRepository.findHistory(storeId, month.atDay(1));
        List<SwapResponse> swaps = shiftSwapService.getTakenOrReverted(storeId, month.atDay(1), month.atEndOfMonth());
        List<ClosingResponse> historyResponses = history.stream().map(ClosingResponse::from).toList();
        Optional<AttendanceClosing> active = history.stream().filter(c -> !c.isCancelled()).findFirst();

        if (active.isPresent()) {
            List<MemberSummaryResponse> summaries = summaryRepository.findByClosingIdWithMember(active.get().getId())
                    .stream()
                    .map(MemberSummaryResponse::from)
                    .toList();
            // 보상이 한 건이라도 지급됐으면 취소할 수 없다 (#17)
            ClosingRewardChecker.RewardCounts rewards = rewardChecker.countRewards(active.get().getId());
            return response(month, ClosingMonthResponse.Status.CLOSED, ClosingResponse.from(active.get()),
                    summaries, List.of(), historyResponses, false, !rewards.hasApproved(), rewards, List.of(), 0, swaps,
                    List.of());
        }

        boolean ended = month.isBefore(YearMonth.now(clock));
        Preview preview = preview(storeId, month);
        List<WorkItemResponse> blockers = ended ? preview.blockers() : List.of();
        // 승인 대기 요청이 있으면 마감할 수 없다 (원래 귀속일·새 귀속일 어느 쪽이든 이 달이면 센다)
        long pendingCorrections = correctionService.countPending(storeId, month);
        // 급여 경고 (퇴근 누락 추정·시급 없음·최저임금 미달은 경고만, 5인 이상 여부 미선택은 마감을 막는다)
        boolean payrollBlocked = ended && payrollChecker().blocksClosing(storeId);
        List<ClosingPayrollChecker.Warning> payrollWarnings = ended && includePayroll
                ? payrollChecker().warnings(storeId, month) : List.of();
        return response(month, ended ? ClosingMonthResponse.Status.OPEN : ClosingMonthResponse.Status.NOT_ENDED, null,
                preview.summaries(), blockers, historyResponses,
                ended && blockers.isEmpty() && pendingCorrections == 0 && !payrollBlocked,
                false, null, correctionService.getCorrected(preview.items()), pendingCorrections, swaps,
                payrollWarnings);
    }

    /**
     * 매장 행을 배타 락으로 잡은 뒤 확인·집계·저장한다. 일정 변경과 출근은 같은 행의 공유 락을 먼저 잡으므로,
     * 마감 중에는 그 쓰기들이 기다리고, 마감은 먼저 시작한 쓰기가 커밋된 뒤의 데이터로 집계한다.
     */
    @Transactional
    public ClosingMonthResponse close(Long storeId, Long userId, YearMonth month) {
        Store store = storeService.lockForUpdate(storeId);
        AttendanceClosing closing = AttendanceClosing.closeMonth(
                store, month, userService.getReference(userId), LocalDateTime.now(clock));
        if (closingRepository.findActive(storeId, closing.getPeriodStart()).isPresent()) {
            throw new BusinessException(ErrorCode.ALREADY_CLOSED);
        }
        Preview preview = preview(storeId, month);
        if (!preview.blockers().isEmpty()) {
            throw new BusinessException(ErrorCode.CLOSING_HAS_WORK_IN_PROGRESS);
        }
        // 수정 요청도 매장 행 공유 락을 잡으므로, 배타 락을 잡은 지금 센 대기 요청 수는 마감이 끝날 때까지 늘지 않는다
        if (correctionService.countPending(storeId, month) > 0) {
            throw new BusinessException(ErrorCode.CLOSING_HAS_PENDING_CORRECTIONS);
        }
        // 시급을 쓰는 매장은 5인 이상 여부를 골라야 급여(가산 여부)를 확정할 수 있다 (설계 결정 1)
        if (payrollChecker().blocksClosing(storeId)) {
            throw new BusinessException(ErrorCode.WORKFORCE_SIZE_NOT_SET);
        }
        // 그 기간의 열린 대타 요청은 모두 시작이 지났다 (끝난 달만 마감). 조회 때 EXPIRED로 보이던 것을 DB에 확정
        shiftSwapService.expireOpen(storeId, closing.getPeriodStart(), closing.getPeriodEnd());

        try {
            closingRepository.saveAndFlush(closing);
        } catch (DataIntegrityViolationException e) {
            // 매장 행 락으로 막히지만, 활성 마감 유니크 제약이 마지막 방어선
            throw new BusinessException(ErrorCode.ALREADY_CLOSED);
        }
        summaryRepository.saveAll(preview.rows().stream()
                .map(row -> AttendanceClosingSummary.snapshot(closing, row.member(), row.tally()))
                .toList());
        // 같은 트랜잭션에서 보상 후보 계산·급여 명세서 생성 (실패하면 마감도 롤백)
        eventPublisher.publishEvent(new AttendanceClosedEvent(storeId, closing.getId(), month));
        return getMonth(storeId, month, true);
    }

    // 스냅샷은 지우지 않고 마감 행에 취소 기록만 남긴다. 다시 마감하면 새 마감과 새 스냅샷이 생긴다
    @Transactional
    public ClosingMonthResponse cancel(Long storeId, Long userId, YearMonth month) {
        storeService.lockForUpdate(storeId);
        AttendanceClosing closing = closingRepository.findActive(storeId, month.atDay(1))
                .orElseThrow(() -> new BusinessException(ErrorCode.CLOSING_NOT_FOUND));
        // 보상이 지급된 마감은 취소할 수 없다 (#17). 승인도 같은 매장 행 락을 잡으므로 확인과 취소 사이에 승인이 끼지 않는다
        if (rewardChecker.countRewards(closing.getId()).hasApproved()) {
            throw new BusinessException(ErrorCode.CLOSING_HAS_APPROVED_REWARD);
        }
        closing.cancel(userService.getReference(userId), LocalDateTime.now(clock));
        // 대기·제외 중인 보상 후보를 무효 처리한다
        eventPublisher.publishEvent(new AttendanceClosingCancelledEvent(storeId, closing.getId()));
        return getMonth(storeId, month, true);
    }

    private ClosingPayrollChecker payrollChecker() {
        return payrollCheckerProvider.getObject();
    }

    private record Row(StoreMember member, AttendanceTally tally) {
    }

    private record Preview(List<Row> rows, List<WorkItemResponse> blockers, List<WorkItemResponse> items) {
        List<MemberSummaryResponse> summaries() {
            return rows.stream().map(r -> MemberSummaryResponse.preview(r.member(), r.tally())).toList();
        }
    }

    // 그 달에 귀속된 근무 항목을 지금 기준으로 판정해 직원별로 집계한다. 근무 항목도 대타도 없는 직원은 빠진다
    // (근무를 모두 넘긴 직원도 보낸 대타가 있으면 행이 생긴다)
    private Preview preview(Long storeId, YearMonth month) {
        List<WorkItemResponse> items = attendanceService.getRecords(storeId, null, month.atDay(1), month.atEndOfMonth());
        Map<Long, AttendanceTally> tallies = tally(items, shiftSwapService.findTaken(scheduleIds(items)));
        Map<Long, StoreMember> members = storeMemberService.findMembers(storeId, tallies.keySet()).stream()
                .collect(Collectors.toMap(StoreMember::getId, Function.identity()));

        List<Row> rows = tallies.entrySet().stream()
                .map(e -> new Row(members.get(e.getKey()), e.getValue()))
                .toList();
        List<WorkItemResponse> blockers = items.stream()
                .filter(i -> i.status() == WorkStatus.BEFORE_WORK || i.status() == WorkStatus.WORKING)
                .toList();
        return new Preview(rows, blockers, items);
    }

    /**
     * 마감 대상 직원별 스냅샷(직원·사용자 함께 조회). 보상 후보 계산의 입력
     */
    public List<AttendanceClosingSummary> getSummaries(Long closingId) {
        return summaryRepository.findByClosingIdWithMember(closingId);
    }

    /** 이 날짜 이후(포함)에 끝나는 활성 마감이 있는지 (그 날부터 적용되는 시급이 마감된 급여에 영향을 주는지) */
    public boolean hasActiveClosingOnOrAfter(Long storeId, LocalDate date) {
        return closingRepository.existsActiveEndingOnOrAfter(storeId, date);
    }

    // 승인 등에서 쓰는 그 달의 활성 마감. 없으면 404 K005
    public AttendanceClosing getActiveClosing(Long storeId, YearMonth month) {
        return closingRepository.findActive(storeId, month.atDay(1))
                .orElseThrow(() -> new BusinessException(ErrorCode.CLOSING_NOT_FOUND));
    }

    /** 근무 항목들이 가리키는 일정 id (대타 조회용) */
    public static List<Long> scheduleIds(List<WorkItemResponse> items) {
        return items.stream().map(WorkItemResponse::scheduleId).filter(Objects::nonNull).distinct().toList();
    }

    /**
     * 직원별 집계 (직원 id 순). 근무 항목과, 그 일정들의 확정 대타 건수를 합친다. 보상 진행 상황도 같은 계산을 쓴다.
     * - 보냄: 원래 담당자였던 확정 대타 수, 받음: 받은 확정 대타 수 (받은 사람이 다시 넘겨도 각각 센다)
     * - 완료: 받은 대타 근무를 지금 담당자로서 퇴근까지 마친(COMPLETED) 일정 수. 일정당 1회이고,
     *   그 일정의 처음 원래 담당자가 되받아 마친 경우는 세지 않는다 (A→B→A로 자기 근무를 대타로 세지 않게)
     * 삭제된 일정의 대타는 일정이 없어 근무 항목에 없으므로 세지 않는다
     */
    public static Map<Long, AttendanceTally> tally(List<WorkItemResponse> items, List<TakenSwapResponse> taken) {
        Map<Long, List<AttendanceTally.Item>> itemsByMember = items.stream()
                .collect(Collectors.groupingBy(WorkItemResponse::memberId,
                        Collectors.mapping(AttendanceClosingService::toTallyItem, Collectors.toList())));
        Map<Long, int[]> swapCounts = countSwaps(items, taken);

        Collection<Long> memberIds = new TreeSet<>(itemsByMember.keySet());
        memberIds.addAll(swapCounts.keySet());
        Map<Long, AttendanceTally> tallies = new LinkedHashMap<>();
        for (Long memberId : memberIds) {
            int[] c = swapCounts.getOrDefault(memberId, new int[3]);
            tallies.put(memberId, AttendanceTally.of(itemsByMember.getOrDefault(memberId, List.of()))
                    .withSwaps(new AttendanceTally.Swaps(c[0], c[1], c[2])));
        }
        return tallies;
    }

    // 직원 id → [보냄, 받음, 완료]
    private static Map<Long, int[]> countSwaps(List<WorkItemResponse> items, List<TakenSwapResponse> taken) {
        Map<Long, int[]> counts = new HashMap<>();
        Map<Long, Long> firstOriginal = new HashMap<>(); // 일정 → 처음 원래 담당자 (taken은 오래된 것부터)
        Map<Long, Set<Long>> takers = new HashMap<>(); // 일정 → 받은 사람들
        for (TakenSwapResponse swap : taken) {
            counts.computeIfAbsent(swap.originalMemberId(), k -> new int[3])[0]++;
            counts.computeIfAbsent(swap.takerMemberId(), k -> new int[3])[1]++;
            firstOriginal.putIfAbsent(swap.scheduleId(), swap.originalMemberId());
            takers.computeIfAbsent(swap.scheduleId(), k -> new HashSet<>()).add(swap.takerMemberId());
        }
        Set<Long> counted = new HashSet<>();
        for (WorkItemResponse item : items) {
            Long scheduleId = item.scheduleId();
            if (scheduleId == null || item.status() != WorkStatus.COMPLETED || !takers.containsKey(scheduleId)) {
                continue;
            }
            Long assignee = item.memberId();
            if (takers.get(scheduleId).contains(assignee) && !assignee.equals(firstOriginal.get(scheduleId))
                    && counted.add(scheduleId)) {
                counts.get(assignee)[2]++;
            }
        }
        return counts;
    }

    /** 근무 항목 1건을 집계 입력으로 (귀속일: 일정 시작일, 일정 외 근무는 출근일). 보상 진행 상황도 같은 계산을 쓴다 */
    public static AttendanceTally.Item toTallyItem(WorkItemResponse item) {
        LocalDateTime attributed = item.scheduledStartAt() != null ? item.scheduledStartAt() : item.clockInAt();
        return new AttendanceTally.Item(attributed.toLocalDate(), item.scheduleId() != null,
                item.attendanceId() != null, item.status(), item.late(), item.earlyLeave(), item.workMinutes());
    }

    private static ClosingMonthResponse response(YearMonth month, ClosingMonthResponse.Status status,
                                                 ClosingResponse closing, List<MemberSummaryResponse> summaries,
                                                 List<WorkItemResponse> blockers, List<ClosingResponse> history,
                                                 boolean closable, boolean cancelable,
                                                 ClosingRewardChecker.RewardCounts rewards,
                                                 List<CorrectedRecordResponse> corrections, long pendingCorrections,
                                                 List<SwapResponse> swaps,
                                                 List<ClosingPayrollChecker.Warning> payrollWarnings) {
        return new ClosingMonthResponse(month, month.atDay(1), month.atEndOfMonth(), status, closing, summaries,
                blockers, history, closable, cancelable, rewards, corrections, pendingCorrections, swaps,
                payrollWarnings);
    }
}
