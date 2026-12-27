package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.domain.AttendanceCorrectionRequest;
import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.repository.AttendanceCorrectionRequestRepository;
import com.seungwon.hrreward.attendance.repository.AttendanceRecordRepository;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.schedule.service.ScheduleService;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberLeftEvent;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttendanceService {

    // 월간 달력(앞뒤 달 포함 6주 = 42일)을 한 번에 조회할 수 있게 42일
    static final int MAX_PERIOD_DAYS = 42;

    private final AttendanceRecordRepository recordRepository;
    private final AttendanceCorrectionRequestRepository requestRepository;
    private final ScheduleService scheduleService;
    private final StoreMemberService storeMemberService;
    private final StoreService storeService;
    private final Clock clock;

    /**
     * 출근. 본인 직원 행을 잠가 같은 직원의 출근·퇴근·일정 수정과 직렬화한다.
     * 열린 기록이 있으면: 퇴근 가능 시간이 지났으면 미퇴근으로 닫고 진행, 아니면 409.
     * 시작 60분 전 ~ 종료 전인 일정 중 아직 연결되지 않은 가장 이른 일정에 연결하고, 없으면 일정 외 근무.
     * 매장 행 공유 락을 먼저 잡아 근태 마감과 직렬화한다. 마감은 끝난 달만, 진행 중 근무가 없을 때만 되므로
     * 출근이 마감된 기간에 귀속될 수 있는 경우는 자정 직전 출근이 마감과 겹칠 때뿐이고, 이 락이 그것을 막는다.
     */
    @Transactional
    public WorkItemResponse clockIn(Long storeId, Long userId) {
        storeService.lockForShare(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        StoreMember member = storeMemberService.lockActiveMemberOfUser(storeId, userId);

        Optional<AttendanceRecord> open = recordRepository.findOpenByMemberId(member.getId());
        if (open.isPresent()) {
            if (!open.get().isExpired(now)) {
                throw new BusinessException(ErrorCode.ALREADY_CLOCKED_IN);
            }
            open.get().markMissedClockOut(now);
            // Hibernate는 INSERT를 UPDATE보다 먼저 실행하므로, 열린 기록 유니크 제약에 걸리지 않게 먼저 반영한다
            recordRepository.flush();
        }

        WorkSchedule schedule = findLinkableSchedule(member.getId(), now);
        AttendanceRecord record = AttendanceRecord.clockIn(member, schedule, now);
        try {
            recordRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException e) {
            // 직원 행 잠금으로 막히지만, 열린 기록·일정 연결 유니크 제약이 마지막 방어선. 어느 제약인지 구분하고 그 밖은 그대로 (#37)
            throw AttendanceConstraints.translate(e);
        }
        return toItem(schedule, record, now, null);
    }

    @Transactional
    public WorkItemResponse clockOut(Long storeId, Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        StoreMember member = storeMemberService.lockActiveMemberOfUser(storeId, userId);
        AttendanceRecord record = recordRepository.findOpenByMemberId(member.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_CLOCKED_IN));
        record.clockOut(now);
        return toItem(record.getSchedule(), record, now, null);
    }

    // 오늘 근무(todaySchedules 참고) + 오늘 시작한 일정 외 근무 + 지금 열린 내 기록 (전날 시작한 야간 근무 포함)
    public List<WorkItemResponse> getMyToday(Long storeId, Long userId) {
        LocalDate today = LocalDate.now(clock);
        return assemble(
                todaySchedules(today, (from, to) -> scheduleService.findSchedulesOfUser(storeId, userId, from, to)),
                recordRepository.findUnscheduledOfUser(storeId, userId, today.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                recordRepository.findOpenByStore(storeId, userId));
    }

    public List<WorkItemResponse> getMine(Long storeId, Long userId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        return assemble(
                scheduleService.findSchedulesOfUser(storeId, userId, start, end),
                recordRepository.findUnscheduledOfUser(storeId, userId, start, end),
                List.of());
    }

    // 관리자: 매장의 오늘 근무(todaySchedules 참고) + 오늘 시작한 일정 외 근무 + 지금 열린 기록
    public List<WorkItemResponse> getToday(Long storeId) {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        return assemble(
                todaySchedules(today, (from, to) -> scheduleService.findSchedules(storeId, null, from, to)),
                recordRepository.findUnscheduled(storeId, null, start, end),
                recordRepository.findOpenByStore(storeId, null));
    }

    /**
     * 오늘 화면의 일정: 오늘 시작한 일정 + 어제 시작해서 아직 끝나지 않은 일정(자정을 넘긴 야간 근무).
     * 끝난 어제 일정은 넣지 않는다. 일정의 소속 날짜(근무 기록·마감·급여)는 그대로 시작일이라
     * 어제 일정이 오늘 기록으로 집계되지는 않는다 (이 목록은 오늘 화면 표시용)
     */
    private List<WorkSchedule> todaySchedules(LocalDate today,
                                              BiFunction<LocalDateTime, LocalDateTime, List<WorkSchedule>> find) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<WorkSchedule> schedules = new ArrayList<>(find.apply(today.minusDays(1).atStartOfDay(), today.atStartOfDay())
                .stream().filter(s -> s.getEndAt().isAfter(now)).toList());
        schedules.addAll(find.apply(today.atStartOfDay(), today.plusDays(1).atStartOfDay()));
        return schedules;
    }

    // 관리자: 기간 근무 기록. memberId가 다른 매장 직원이면 404 M005
    public List<WorkItemResponse> getRecords(Long storeId, Long memberId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        if (memberId != null) {
            storeMemberService.getMember(storeId, memberId);
        }
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        return assemble(
                scheduleService.findSchedules(storeId, memberId, start, end),
                recordRepository.findUnscheduled(storeId, memberId, start, end),
                List.of());
    }

    /**
     * 출근 중 퇴사(LEFT)하면 열린 기록을 퇴사 시각으로 미퇴근 처리한다. 퇴사 처리와 같은 트랜잭션에서 동기로 실행된다.
     * 재가입하면 같은 직원 행을 재사용하므로, 열어 두면 다음 출근이 "이미 출근함"으로 막힌다
     */
    @EventListener
    @Transactional
    public void handleMemberLeft(StoreMemberLeftEvent event) {
        LocalDateTime now = LocalDateTime.now(clock);
        // 동시에 들어온 출근·퇴근과 직렬화
        storeMemberService.lockMembers(event.storeId(), List.of(event.memberId()));
        recordRepository.findOpenByMemberId(event.memberId())
                .ifPresent(record -> record.markMissedClockOut(now));
    }

    private WorkSchedule findLinkableSchedule(Long memberId, LocalDateTime now) {
        List<WorkSchedule> candidates = scheduleService.findClockInCandidates(memberId, now);
        if (candidates.isEmpty()) {
            return null;
        }
        // 무효 처리된 기록만 연결된 일정은 다시 연결할 수 있다
        Set<Long> linked = new HashSet<>(recordRepository.findActiveLinkedScheduleIds(
                candidates.stream().map(WorkSchedule::getId).toList()));
        return candidates.stream().filter(s -> !linked.contains(s.getId())).findFirst().orElse(null);
    }

    /**
     * 일정(+연결된 출근)과 일정 외 출근, 추가로 포함할 열린 기록을 근무 항목으로 합친다.
     * 같은 기록이 두 번 나오지 않게 기록 id로 거른다. 정렬: 예정 시작(없으면 출근) 시각, 직원 id 순.
     * 대기 중인 수정 요청은 항목 수와 관계없이 한 번에 읽어 붙인다 (N+1 방지)
     */
    private List<WorkItemResponse> assemble(List<WorkSchedule> schedules,
                                            List<AttendanceRecord> unscheduled, List<AttendanceRecord> open) {
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, AttendanceRecord> bySchedule = schedules.isEmpty()
                ? Map.of()
                : recordRepository.findByScheduleIdIn(schedules.stream().map(WorkSchedule::getId).toList()).stream()
                .collect(Collectors.toMap(r -> r.getSchedule().getId(), Function.identity()));

        List<Pair> pairs = new ArrayList<>();
        Set<Long> included = new HashSet<>();
        for (WorkSchedule schedule : schedules) {
            AttendanceRecord record = bySchedule.get(schedule.getId());
            if (record != null) {
                included.add(record.getId());
            }
            pairs.add(new Pair(schedule, record));
        }
        for (AttendanceRecord record : unscheduled) {
            if (included.add(record.getId())) {
                pairs.add(new Pair(null, record));
            }
        }
        for (AttendanceRecord record : open) {
            if (included.add(record.getId())) {
                pairs.add(new Pair(record.getSchedule(), record));
            }
        }

        Pending pending = findPending(pairs);
        List<WorkItemResponse> items = new ArrayList<>(pairs.size());
        for (Pair pair : pairs) {
            items.add(toItem(pair.schedule(), pair.record(), now, pending.of(pair)));
        }
        items.sort(Comparator
                .comparing((WorkItemResponse i) -> i.scheduledStartAt() != null ? i.scheduledStartAt() : i.clockInAt())
                .thenComparing(WorkItemResponse::memberId));
        return items;
    }

    /** 기록 한 건을 근무 항목으로 (수정·추가·되돌리기 응답). 대기 요청도 붙인다 */
    public WorkItemResponse toItem(WorkSchedule schedule, AttendanceRecord record) {
        Pair pair = new Pair(schedule, record);
        return toItem(schedule, record, LocalDateTime.now(clock), findPending(List.of(pair)).of(pair));
    }

    private record Pair(WorkSchedule schedule, AttendanceRecord record) {
    }

    private record Pending(Map<Long, AttendanceCorrectionRequest> byRecord,
                           Map<Long, AttendanceCorrectionRequest> addBySchedule) {

        // 기록이 있으면 그 기록의 수정 요청, 없으면 그 일정에 추가하려는 요청
        AttendanceCorrectionRequest of(Pair pair) {
            if (pair.record() != null) {
                return byRecord.get(pair.record().getId());
            }
            return pair.schedule() != null ? addBySchedule.get(pair.schedule().getId()) : null;
        }
    }

    private Pending findPending(List<Pair> pairs) {
        List<Long> recordIds = pairs.stream().map(Pair::record).filter(Objects::nonNull).map(AttendanceRecord::getId)
                .toList();
        List<Long> scheduleIds = pairs.stream().filter(p -> p.record() == null && p.schedule() != null)
                .map(p -> p.schedule().getId()).toList();
        if (recordIds.isEmpty() && scheduleIds.isEmpty()) {
            return new Pending(Map.of(), Map.of());
        }
        Map<Long, AttendanceCorrectionRequest> byRecord = new HashMap<>();
        Map<Long, AttendanceCorrectionRequest> addBySchedule = new HashMap<>();
        // IN ()을 피하려고 빈 목록에는 존재하지 않는 id 0을 넣는다
        for (AttendanceCorrectionRequest request : requestRepository.findPendingByRecordOrSchedule(
                recordIds.isEmpty() ? List.of(0L) : recordIds, scheduleIds.isEmpty() ? List.of(0L) : scheduleIds)) {
            if (request.getRecord() != null) {
                byRecord.put(request.getRecord().getId(), request);
            } else if (request.getSchedule() != null) {
                addBySchedule.put(request.getSchedule().getId(), request);
            }
        }
        return new Pending(byRecord, addBySchedule);
    }

    // 지각·조퇴는 기록에 저장된(출근·추가 시점) 허용 시간과 반영된 시각으로 판정한다
    private static WorkItemResponse toItem(WorkSchedule schedule, AttendanceRecord record, LocalDateTime now,
                                           AttendanceCorrectionRequest pending) {
        WorkStatusPolicy.Shift shift = schedule == null ? null
                : new WorkStatusPolicy.Shift(schedule.getStartAt(), schedule.getEndAt(), schedule.getBreakMinutes());
        WorkStatusPolicy.Result result = WorkStatusPolicy.evaluate(
                shift, record == null ? null : record.toPunch(), now);
        return WorkItemResponse.of(schedule, record, result, pending);
    }

    private static void validatePeriod(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > MAX_PERIOD_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "조회 기간은 1~" + MAX_PERIOD_DAYS + "일이어야 합니다.");
        }
    }
}
