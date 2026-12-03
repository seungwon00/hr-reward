package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttendanceService {

    // 월간 달력(앞뒤 달 포함 6주 = 42일)을 한 번에 조회할 수 있게 42일
    static final int MAX_PERIOD_DAYS = 42;

    private final AttendanceRecordRepository recordRepository;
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
            // 직원 행 잠금으로 막히지만, 열린 기록·일정 연결 유니크 제약이 마지막 방어선
            throw new BusinessException(ErrorCode.ALREADY_CLOCKED_IN);
        }
        return toItem(schedule, record, now);
    }

    @Transactional
    public WorkItemResponse clockOut(Long storeId, Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        StoreMember member = storeMemberService.lockActiveMemberOfUser(storeId, userId);
        AttendanceRecord record = recordRepository.findOpenByMemberId(member.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_CLOCKED_IN));
        record.clockOut(now);
        return toItem(record.getSchedule(), record, now);
    }

    // 오늘 시작하는 내 근무 + 지금 열린 내 기록 (전날 시작한 야간 근무 포함)
    public List<WorkItemResponse> getMyToday(Long storeId, Long userId) {
        LocalDate today = LocalDate.now(clock);
        return assemble(
                scheduleService.findSchedulesOfUser(storeId, userId, today.atStartOfDay(), today.plusDays(1).atStartOfDay()),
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

    // 관리자: 오늘 시작하는 매장 근무 + 지금 열린 기록
    public List<WorkItemResponse> getToday(Long storeId) {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        return assemble(
                scheduleService.findSchedules(storeId, null, start, end),
                recordRepository.findUnscheduled(storeId, null, start, end),
                recordRepository.findOpenByStore(storeId, null));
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
        Set<Long> linked = new HashSet<>(recordRepository.findLinkedScheduleIds(
                candidates.stream().map(WorkSchedule::getId).toList()));
        return candidates.stream().filter(s -> !linked.contains(s.getId())).findFirst().orElse(null);
    }

    /**
     * 일정(+연결된 출근)과 일정 외 출근, 추가로 포함할 열린 기록을 근무 항목으로 합친다.
     * 같은 기록이 두 번 나오지 않게 기록 id로 거른다. 정렬: 예정 시작(없으면 출근) 시각, 직원 id 순
     */
    private List<WorkItemResponse> assemble(List<WorkSchedule> schedules,
                                            List<AttendanceRecord> unscheduled, List<AttendanceRecord> open) {
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, AttendanceRecord> bySchedule = schedules.isEmpty()
                ? Map.of()
                : recordRepository.findByScheduleIdIn(schedules.stream().map(WorkSchedule::getId).toList()).stream()
                .collect(Collectors.toMap(r -> r.getSchedule().getId(), Function.identity()));

        List<WorkItemResponse> items = new ArrayList<>();
        Set<Long> included = new HashSet<>();
        for (WorkSchedule schedule : schedules) {
            AttendanceRecord record = bySchedule.get(schedule.getId());
            if (record != null) {
                included.add(record.getId());
            }
            items.add(toItem(schedule, record, now));
        }
        for (AttendanceRecord record : unscheduled) {
            if (included.add(record.getId())) {
                items.add(toItem(null, record, now));
            }
        }
        for (AttendanceRecord record : open) {
            if (included.add(record.getId())) {
                items.add(toItem(record.getSchedule(), record, now));
            }
        }
        items.sort(Comparator
                .comparing((WorkItemResponse i) -> i.scheduledStartAt() != null ? i.scheduledStartAt() : i.clockInAt())
                .thenComparing(WorkItemResponse::memberId));
        return items;
    }

    // 지각·조퇴는 기록에 저장된(출근 시점) 허용 시간으로 판정한다
    private static WorkItemResponse toItem(WorkSchedule schedule, AttendanceRecord record, LocalDateTime now) {
        WorkStatusPolicy.Shift shift = schedule == null ? null
                : new WorkStatusPolicy.Shift(schedule.getStartAt(), schedule.getEndAt(), schedule.getBreakMinutes());
        WorkStatusPolicy.Result result = WorkStatusPolicy.evaluate(
                shift, record == null ? null : record.toPunch(), now);
        return WorkItemResponse.of(schedule, record, result);
    }

    private static void validatePeriod(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > MAX_PERIOD_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "조회 기간은 1~" + MAX_PERIOD_DAYS + "일이어야 합니다.");
        }
    }
}
