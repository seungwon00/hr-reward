package com.seungwon.hrreward.schedule.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.schedule.dto.request.ScheduleCreateRequest;
import com.seungwon.hrreward.schedule.dto.request.ScheduleUpdateRequest;
import com.seungwon.hrreward.schedule.dto.response.ScheduleCopyResponse;
import com.seungwon.hrreward.schedule.dto.response.ScheduleResponse;
import com.seungwon.hrreward.schedule.repository.WorkScheduleRepository;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberLeftEvent;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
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
import java.util.List;
import java.util.Set;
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
    private final Clock clock;

    // from ~ to(포함) 날짜에 시작하는 매장 근무
    public List<ScheduleResponse> getSchedules(Long storeId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        return scheduleRepository.findByStoreWithMember(storeId, from.atStartOfDay(), to.plusDays(1).atStartOfDay())
                .stream()
                .map(ScheduleResponse::from)
                .toList();
    }

    public List<ScheduleResponse> getMySchedules(Long storeId, Long userId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        return scheduleRepository.findByStoreAndUser(storeId, userId, from.atStartOfDay(), to.plusDays(1).atStartOfDay())
                .stream()
                .map(ScheduleResponse::from)
                .toList();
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
        return ScheduleResponse.from(scheduleRepository.save(schedule));
    }

    // 출근이 연결된 일정은 판정 기준(시작·종료·휴게)이 바뀌지 않도록 수정·삭제를 막는다.
    // 출근도 같은 직원 행을 잠그므로, 확인과 출근 연결이 동시에 일어나지 않는다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    // 마감된 달로 옮겨 넣는 것과 마감된 달에서 빼내는 것을 모두 막는다
    public ScheduleResponse update(Long storeId, Long scheduleId, ScheduleUpdateRequest request) {
        storeService.lockForShare(storeId);
        WorkSchedule schedule = findSchedule(storeId, scheduleId);
        requireNotClosed(storeId, schedule.getStartAt().toLocalDate());
        requireNotClosed(storeId, request.startAt().toLocalDate());
        storeMemberService.lockActiveMember(storeId, schedule.getMember().getId());
        requireNoAttendance(schedule);
        schedule.reschedule(request.startAt(), request.endAt(), request.breakMinutes());
        requireNoOverlap(schedule.getMember().getId(), schedule.getId(), schedule.getStartAt(), schedule.getEndAt());
        return ScheduleResponse.from(schedule);
    }

    // 퇴사한 직원의 지난 일정도 지울 수 있어 ACTIVE 확인 없이 잠그기만 한다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(Long storeId, Long scheduleId) {
        storeService.lockForShare(storeId);
        WorkSchedule schedule = findSchedule(storeId, scheduleId);
        requireNotClosed(storeId, schedule.getStartAt().toLocalDate());
        storeMemberService.lockMembers(storeId, List.of(schedule.getMember().getId()));
        requireNoAttendance(schedule);
        scheduleRepository.delete(schedule);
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

        Set<Long> lockedIds = storeMemberService.lockMembers(storeId,
                        scheduleRepository.findMemberIds(storeId, sourceFrom, targetFrom))
                .stream().map(StoreMember::getId).collect(Collectors.toSet());
        int created = 0;
        int skipped = 0;
        for (WorkSchedule source : scheduleRepository.findByStoreWithMember(storeId, sourceFrom, targetFrom)) {
            if (!lockedIds.contains(source.getMember().getId())) {
                continue;
            }
            WorkSchedule copy = source.copyAfterDays(7);
            if (source.getMember().getStatus() != StoreMemberStatus.ACTIVE
                    || scheduleRepository.existsOverlap(source.getMember().getId(), null, copy.getStartAt(), copy.getEndAt())) {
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
     * 직원 행을 잠가 출근 연결과 동시에 일어나지 않게 한다.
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
            scheduleRepository.deleteAllByIdIn(deletable);
        }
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
