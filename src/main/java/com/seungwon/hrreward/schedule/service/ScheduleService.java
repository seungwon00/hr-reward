package com.seungwon.hrreward.schedule.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.service.PublicHolidayService;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.schedule.dto.request.ScheduleCreateRequest;
import com.seungwon.hrreward.schedule.dto.request.ScheduleUpdateRequest;
import com.seungwon.hrreward.schedule.dto.response.ScheduleCopyResponse;
import com.seungwon.hrreward.schedule.dto.response.ScheduleResponse;
import com.seungwon.hrreward.schedule.dto.response.ScheduleSwapResponse;
import com.seungwon.hrreward.schedule.dto.response.ScheduleYearSummaryResponse;
import com.seungwon.hrreward.schedule.repository.WorkScheduleRepository;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberLeftEvent;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ScheduleService {

    // 월간 달력(앞뒤 달 포함 6주 = 42일)을 한 번에 조회할 수 있게 42일
    static final int MAX_PERIOD_DAYS = 42;
    static final Duration CLOCK_IN_EARLY_WINDOW = Duration.ofMinutes(60);

    private final WorkScheduleRepository scheduleRepository;
    private final StoreMemberService storeMemberService;
    private final ScheduleAttendanceChecker attendanceChecker;
    private final ClosedPeriodChecker closedPeriodChecker;
    private final StoreService storeService;
    private final ScheduleSwaps scheduleSwaps;
    private final Clock clock;

    // from ~ to(포함) 날짜에 시작하는 매장 근무
    public List<ScheduleResponse> getSchedules(Long storeId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        return withSwaps(scheduleRepository.findByStoreWithMember(
                storeId, from.atStartOfDay(), to.plusDays(1).atStartOfDay()));
    }

    public List<ScheduleResponse> getMySchedules(Long storeId, Long userId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        return withSwaps(scheduleRepository.findByStoreAndUser(
                storeId, userId, from.atStartOfDay(), to.plusDays(1).atStartOfDay()));
    }

    /**
     * 연간 달력: 그 해 날짜별 근무 수·근무한 직원 수·근무 시간(휴게 제외). 근무 시작일 기준.
     * 사장님·매니저는 매장 전체 또는 memberId 한 명, 직원은 본인만 (memberId를 비우면 본인, 다른 사람이면 403).
     * 다른 매장의 memberId면 404
     */
    public ScheduleYearSummaryResponse getYearSummary(Long storeId, Long userId, int year, Long memberId) {
        PublicHolidayService.requireYearInRange(year);
        return yearSummary(storeId, year, summaryTarget(storeId, userId, memberId));
    }

    // 내 근무 연간 달력: 역할과 관계없이 본인 근무만 (사장님·매니저도)
    public ScheduleYearSummaryResponse getMyYearSummary(Long storeId, Long userId, int year) {
        PublicHolidayService.requireYearInRange(year);
        return yearSummary(storeId, year, storeMemberService.getActor(storeId, userId).memberId());
    }

    private ScheduleYearSummaryResponse yearSummary(Long storeId, int year, Long target) {
        LocalDate first = LocalDate.of(year, 1, 1);
        List<WorkSchedule> schedules = scheduleRepository.findByStoreWithMember(
                storeId, first.atStartOfDay(), first.plusYears(1).atStartOfDay());

        Map<LocalDate, List<WorkSchedule>> byDate = schedules.stream()
                .filter(s -> target == null || s.getMember().getId().equals(target))
                .collect(Collectors.groupingBy(s -> s.getStartAt().toLocalDate(), TreeMap::new, Collectors.toList()));
        List<ScheduleYearSummaryResponse.Day> days = byDate.entrySet().stream()
                .map(e -> new ScheduleYearSummaryResponse.Day(e.getKey(), e.getValue().size(),
                        (int) e.getValue().stream().map(s -> s.getMember().getId()).distinct().count(),
                        e.getValue().stream().mapToLong(WorkSchedule::workMinutes).sum()))
                .toList();
        return new ScheduleYearSummaryResponse(year, storeService.getCreatedYear(storeId), days,
                closedPeriodChecker.closedMonths(storeId, year));
    }

    // 집계할 직원 (null = 매장 전체)
    private Long summaryTarget(Long storeId, Long userId, Long memberId) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        if (!actor.role().isAtLeast(StoreRole.MANAGER)) {
            if (memberId != null && !memberId.equals(actor.memberId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
            return actor.memberId();
        }
        return memberId == null ? null : storeMemberService.getMember(storeId, memberId).getId();
    }

    /**
     * 직원 행을 먼저 잠근 뒤 겹침을 검사한다. 같은 직원에 대한 동시 등록·수정이 직렬화되어 겹친 근무가 생기지 않고,
     * 퇴사 처리(직원 행 UPDATE)와도 순서가 정해져 LEFT 직원에게 일정이 새로 붙지 않는다.
     * 쓰기 메서드는 모두 매장 행 공유 락을 먼저 잡고 마감 여부를 확인한다 (근태 마감과 직렬화).
     * 쓰기는 READ COMMITTED로 실행해서, 직원 행 락을 기다리는 동안 커밋된 일정·출근을 겹침·출근 연결 검사가 본다.
     * (REPEATABLE READ면 트랜잭션의 첫 일반 조회 시점 스냅샷을 계속 읽어서 락을 기다린 뒤에도 그 변경이 보이지 않는다.)
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ScheduleResponse create(Long storeId, ScheduleCreateRequest request) {
        storeService.lockForShare(storeId);
        requireNotClosed(storeId, request.startAt().toLocalDate());
        StoreMember member = storeMemberService.lockActiveMember(storeId, request.memberId());
        WorkSchedule schedule = WorkSchedule.create(member, request.startAt(), request.endAt(), request.breakMinutes());
        requireNoOverlap(member.getId(), null, schedule.getStartAt(), schedule.getEndAt());
        return ScheduleResponse.from(scheduleRepository.save(schedule), null);
    }

    // 출근이 연결된 일정은 판정 기준(시작·종료·휴게)이 바뀌지 않도록 수정·삭제를 막는다.
    // 출근도 같은 직원 행을 잠그므로, 확인과 출근 연결이 동시에 일어나지 않는다.
    // 대타로 담당자가 바뀔 수 있어 담당자 id만 읽고 잠근 뒤 일정을 읽는다 (그사이 바뀌었으면 W013).
    // 수정하면 그 일정의 열린 대타 요청은 자동 취소된다 (받을 사람이 본 시간과 달라지므로)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    // 마감된 달로 옮겨 넣는 것과 마감된 달에서 빼내는 것을 모두 막는다
    public ScheduleResponse update(Long storeId, Long scheduleId, ScheduleUpdateRequest request) {
        storeService.lockForShare(storeId);
        Long memberId = getMemberId(storeId, scheduleId);
        storeMemberService.lockActiveMember(storeId, memberId);
        WorkSchedule schedule = getLockedSchedule(storeId, scheduleId, memberId);
        requireNotClosed(storeId, schedule.getStartAt().toLocalDate());
        requireNotClosed(storeId, request.startAt().toLocalDate());
        requireNoAttendance(schedule);
        schedule.reschedule(request.startAt(), request.endAt(), request.breakMinutes());
        requireNoOverlap(memberId, schedule.getId(), schedule.getStartAt(), schedule.getEndAt());
        scheduleSwaps.beforeScheduleUpdated(scheduleId);
        return ScheduleResponse.from(schedule, scheduleSwaps.findActive(List.of(scheduleId)).get(scheduleId));
    }

    // 퇴사한 직원의 지난 일정도 지울 수 있어 ACTIVE 확인 없이 잠그기만 한다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(Long storeId, Long scheduleId) {
        storeService.lockForShare(storeId);
        Long memberId = getMemberId(storeId, scheduleId);
        storeMemberService.lockMembers(storeId, List.of(memberId));
        WorkSchedule schedule = getLockedSchedule(storeId, scheduleId, memberId);
        requireNotClosed(storeId, schedule.getStartAt().toLocalDate());
        requireNoAttendance(schedule);
        scheduleSwaps.beforeSchedulesDeleted(List.of(scheduleId), false);
        scheduleRepository.delete(schedule);
    }

    // 대타: 잠글 담당자 id. 다른 매장의 scheduleId면 404
    public Long getMemberId(Long storeId, Long scheduleId) {
        return scheduleRepository.findMemberId(scheduleId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }

    /**
     * 담당자 행을 잠근 뒤 일정을 읽는다. 잠그기 전에 읽은 담당자(lockedMemberId)와 지금 담당자가 다르면
     * 그사이 대타 확정·되돌리기가 커밋된 것이라 W013 (잠근 직원이 이 일정의 담당자가 아니다)
     */
    public WorkSchedule getLockedSchedule(Long storeId, Long scheduleId, Long lockedMemberId) {
        WorkSchedule schedule = findSchedule(storeId, scheduleId);
        if (!schedule.getMember().getId().equals(lockedMemberId)) {
            throw new BusinessException(ErrorCode.SCHEDULE_CHANGED);
        }
        return schedule;
    }

    // 대타 올리기·받기·되돌리기 공통 조건: 시작 전, 마감 안 됨, 출근 연결 없음. 담당자 행을 잠근 뒤 호출한다
    public void requireSwappable(WorkSchedule schedule, LocalDateTime now) {
        if (!schedule.getStartAt().isAfter(now)) {
            throw new BusinessException(ErrorCode.SWAP_SHIFT_STARTED);
        }
        requireNotClosed(schedule.getStore().getId(), schedule.getStartAt().toLocalDate());
        requireNoAttendance(schedule);
    }

    // 대타 확정·되돌리기: 새 담당자의 다른 근무와 겹치면 409. 현재·새 담당자 행을 모두 잠근 뒤 호출한다
    public void reassign(WorkSchedule schedule, StoreMember assignee) {
        requireNoOverlap(assignee.getId(), schedule.getId(), schedule.getStartAt(), schedule.getEndAt());
        schedule.reassignTo(assignee);
    }

    public boolean hasOverlap(Long memberId, LocalDateTime startAt, LocalDateTime endAt) {
        return scheduleRepository.existsOverlap(memberId, null, startAt, endAt);
    }

    // 출근 시 연결할 후보: 시작 60분 전부터 종료 전까지, 시작이 이른 순. 이미 연결된 일정은 attendance가 거른다
    public List<WorkSchedule> findClockInCandidates(Long memberId, LocalDateTime now) {
        return scheduleRepository.findClockInCandidates(memberId, now.plus(CLOCK_IN_EARLY_WINDOW), now);
    }

    // 근무 기록 조회용: [from, to)에 시작하는 일정 (memberId가 null이면 매장 전체)
    public List<WorkSchedule> findSchedules(Long storeId, Long memberId, LocalDateTime from, LocalDateTime to) {
        return scheduleRepository.findByStoreAndMember(storeId, memberId, from, to);
    }

    // 출퇴근 기록 추가에서 연결할 일정. 다른 매장의 scheduleId면 404
    public WorkSchedule getSchedule(Long storeId, Long scheduleId) {
        return findSchedule(storeId, scheduleId);
    }

    public List<WorkSchedule> findSchedulesOfUser(Long storeId, Long userId, LocalDateTime from, LocalDateTime to) {
        return scheduleRepository.findByStoreAndUser(storeId, userId, from, to);
    }

    /**
     * weekStart(월요일) 주로 그 전 주 일정을 같은 요일·시각으로 복사한다.
     * ACTIVE가 아닌 직원의 일정과, 대상 주의 기존 근무와 겹치는 일정은 건너뛰고 개수만 알려 준다.
     * 직원 행을 id 순으로 먼저 잠가(최신 상태로 읽힘) 개별 등록·퇴사 처리와 직렬화한다.
     * 대상 주에 마감된 날이 하루라도 있으면 전체를 409로 막는다.
     * READ COMMITTED라 잠근 뒤 읽는 원본에 그사이 추가된 다른 직원의 일정이 섞일 수 있어, 잠근 직원의 일정만 복사한다.
     * 대타로 받은 근무는 받은 사람이 아니라 원래 담당자에게 복사한다 (대타가 다음 주 정규 근무로 굳지 않게).
     * 원래 담당자도 같이 잠그되, 잠근 뒤 다시 확인한 원래 담당자가 잠근 목록에 없으면(그사이 대타 확정) 건너뛴다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ScheduleCopyResponse copyPreviousWeek(Long storeId, LocalDate weekStart) {
        if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "weekStart는 월요일이어야 합니다.");
        }
        storeService.lockForShare(storeId);
        if (closedPeriodChecker.isClosed(storeId, weekStart, weekStart.plusDays(6))) {
            throw new BusinessException(ErrorCode.ATTENDANCE_PERIOD_CLOSED);
        }
        LocalDateTime targetFrom = weekStart.atStartOfDay();
        LocalDateTime sourceFrom = targetFrom.minusDays(7);

        Set<Long> toLock = new HashSet<>(scheduleRepository.findMemberIds(storeId, sourceFrom, targetFrom));
        toLock.addAll(scheduleSwaps.findOriginalMembers(
                scheduleRepository.findIds(storeId, sourceFrom, targetFrom)).values());
        Map<Long, StoreMember> locked = storeMemberService.lockMembers(storeId, toLock).stream()
                .collect(Collectors.toMap(StoreMember::getId, Function.identity()));

        List<WorkSchedule> sources = scheduleRepository.findByStoreWithMember(storeId, sourceFrom, targetFrom).stream()
                .filter(source -> locked.containsKey(source.getMember().getId()))
                .toList();
        Map<Long, Long> originals = scheduleSwaps.findOriginalMembers(sources.stream().map(WorkSchedule::getId).toList());
        int created = 0;
        int skipped = 0;
        for (WorkSchedule source : sources) {
            StoreMember assignee = locked.get(originals.getOrDefault(source.getId(), source.getMember().getId()));
            if (assignee == null || assignee.getStatus() != StoreMemberStatus.ACTIVE) {
                skipped++;
                continue;
            }
            WorkSchedule copy = source.copyAfterDays(7, assignee);
            if (scheduleRepository.existsOverlap(assignee.getId(), null, copy.getStartAt(), copy.getEndAt())) {
                skipped++;
                continue;
            }
            scheduleRepository.save(copy);
            created++;
        }
        return new ScheduleCopyResponse(created, skipped);
    }

    /**
     * 퇴사(LEFT) 시 아직 시작하지 않은 일정을 지운다. 퇴사 처리와 같은 트랜잭션에서 동기로 실행된다.
     * 시작 60분 전부터 출근을 연결할 수 있어, 시작 전 일정이라도 출근이 연결됐으면 기록이라 남긴다.
     * 직원 행을 잠가 출근 연결·대타 확정·일정 추가와 동시에 일어나지 않게 한다. 락 뒤의 조회가 락 대기 중 커밋된 것을
     * 보도록 퇴사 트랜잭션은 READ COMMITTED다 (StoreMemberLeftEvent).
     * 지우는 일정의 열린 대타 요청은 자동 취소하고, 요청들의 일정 연결을 끊는다 (받은 대타도 지우며 원래 담당자로 되돌리지 않는다)
     */
    @EventListener
    @Transactional
    public void handleMemberLeft(StoreMemberLeftEvent event) {
        storeMemberService.lockMembers(event.storeId(), List.of(event.memberId()));
        List<Long> notStarted = scheduleRepository.findNotStartedIds(event.memberId(), LocalDateTime.now(clock));
        if (notStarted.isEmpty()) {
            return;
        }
        Set<Long> linked = attendanceChecker.scheduleIdsWithAttendance(notStarted);
        List<Long> deletable = notStarted.stream().filter(id -> !linked.contains(id)).toList();
        if (!deletable.isEmpty()) {
            scheduleSwaps.beforeSchedulesDeleted(deletable, true);
            // 이중 방어: 퇴사자 일정만 지운다. 직원 락 뒤 READ COMMITTED 조회라 개수가 다를 수 없지만, 다르면
            // 다른 사람 일정을 건드렸을 수 있는 대타 정리까지 퇴사 처리 전체를 롤백한다
            int deleted = scheduleRepository.deleteOfMember(deletable, event.memberId());
            if (deleted != deletable.size()) {
                throw new IllegalStateException("퇴사자 일정이 아닌 일정이 삭제 대상에 포함됨: " + deletable);
            }
        }
    }

    private List<ScheduleResponse> withSwaps(List<WorkSchedule> schedules) {
        Map<Long, ScheduleSwapResponse> swaps = scheduleSwaps.findActive(schedules.stream().map(WorkSchedule::getId).toList());
        return schedules.stream()
                .map(schedule -> ScheduleResponse.from(schedule, swaps.get(schedule.getId())))
                .toList();
    }

    // 근무는 시작한 날에 귀속된다
    private void requireNotClosed(Long storeId, LocalDate workDay) {
        if (closedPeriodChecker.isClosed(storeId, workDay, workDay)) {
            throw new BusinessException(ErrorCode.ATTENDANCE_PERIOD_CLOSED);
        }
    }

    private void requireNoAttendance(WorkSchedule schedule) {
        if (attendanceChecker.hasAttendance(schedule.getId())) {
            throw new BusinessException(ErrorCode.SCHEDULE_HAS_ATTENDANCE);
        }
    }

    // 다른 매장의 scheduleId면 존재 여부를 드러내지 않도록 404
    private WorkSchedule findSchedule(Long storeId, Long scheduleId) {
        return scheduleRepository.findByIdAndStoreId(scheduleId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND));
    }

    private void requireNoOverlap(Long memberId, Long excludeId, LocalDateTime startAt, LocalDateTime endAt) {
        if (scheduleRepository.existsOverlap(memberId, excludeId, startAt, endAt)) {
            throw new BusinessException(ErrorCode.SCHEDULE_OVERLAP);
        }
    }

    private static void validatePeriod(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > MAX_PERIOD_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "조회 기간은 1~" + MAX_PERIOD_DAYS + "일이어야 합니다.");
        }
    }
}
