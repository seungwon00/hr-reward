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
import com.seungwon.hrreward.store.dto.response.AttendanceSettingsResponse;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import lombok.RequiredArgsConstructor;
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

    static final int MAX_PERIOD_DAYS = 31;

    private final AttendanceRecordRepository recordRepository;
    private final ScheduleService scheduleService;
    private final StoreMemberService storeMemberService;
    private final StoreService storeService;
    private final Clock clock;

    /**
     * 출근. 본인 직원 행을 잠가 같은 직원의 출근·퇴근·일정 수정과 직렬화한다.
     * 열린 기록이 있으면: 퇴근 가능 시간이 지났으면 미퇴근으로 닫고 진행, 아니면 409.
     * 시작 60분 전 ~ 종료 전인 일정 중 아직 연결되지 않은 가장 이른 일정에 연결하고, 없으면 일정 외 근무.
     */
    @Transactional
    public WorkItemResponse clockIn(Long storeId, Long userId) {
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
        return toItem(schedule, record, graceOf(storeId), now);
    }

    @Transactional
    public WorkItemResponse clockOut(Long storeId, Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        StoreMember member = storeMemberService.lockActiveMemberOfUser(storeId, userId);
        AttendanceRecord record = recordRepository.findOpenByMemberId(member.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_CLOCKED_IN));
        record.clockOut(now);
        return toItem(record.getSchedule(), record, graceOf(storeId), now);
    }

    // 오늘 시작하는 내 근무 + 지금 열린 내 기록 (전날 시작한 야간 근무 포함)
    public List<WorkItemResponse> getMyToday(Long storeId, Long userId) {
        LocalDate today = LocalDate.now(clock);
        return assemble(storeId,
                scheduleService.findSchedulesOfUser(storeId, userId, today.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                recordRepository.findUnscheduledOfUser(storeId, userId, today.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                recordRepository.findOpenByStore(storeId, userId));
    }

    public List<WorkItemResponse> getMine(Long storeId, Long userId, LocalDate from, LocalDate to) {
        validatePeriod(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        return assemble(storeId,
                scheduleService.findSchedulesOfUser(storeId, userId, start, end),
                recordRepository.findUnscheduledOfUser(storeId, userId, start, end),
                List.of());
    }

    // 관리자: 오늘 시작하는 매장 근무 + 지금 열린 기록
    public List<WorkItemResponse> getToday(Long storeId) {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();
        return assemble(storeId,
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
        return assemble(storeId,
                scheduleService.findSchedules(storeId, memberId, start, end),
                recordRepository.findUnscheduled(storeId, memberId, start, end),
                List.of());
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
    private List<WorkItemResponse> assemble(Long storeId, List<WorkSchedule> schedules,
                                            List<AttendanceRecord> unscheduled, List<AttendanceRecord> open) {
        LocalDateTime now = LocalDateTime.now(clock);
        WorkStatusPolicy.Grace grace = graceOf(storeId);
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
            items.add(toItem(schedule, record, grace, now));
        }
        for (AttendanceRecord record : unscheduled) {
            if (included.add(record.getId())) {
                items.add(toItem(null, record, grace, now));
            }
        }
        for (AttendanceRecord record : open) {
            if (included.add(record.getId())) {
                items.add(toItem(record.getSchedule(), record, grace, now));
            }
        }
        items.sort(Comparator
                .comparing((WorkItemResponse i) -> i.scheduledStartAt() != null ? i.scheduledStartAt() : i.clockInAt())
                .thenComparing(WorkItemResponse::memberId));
        return items;
    }

    private static WorkItemResponse toItem(WorkSchedule schedule, AttendanceRecord record,
                                           WorkStatusPolicy.Grace grace, LocalDateTime now) {
        WorkStatusPolicy.Shift shift = schedule == null ? null
                : new WorkStatusPolicy.Shift(schedule.getStartAt(), schedule.getEndAt(), schedule.getBreakMinutes());
        WorkStatusPolicy.Result result = WorkStatusPolicy.evaluate(
                shift, record == null ? null : record.toPunch(), grace, now);
        return WorkItemResponse.of(schedule, record, result);
    }

    private WorkStatusPolicy.Grace graceOf(Long storeId) {
        AttendanceSettingsResponse settings = storeService.getAttendanceSettings(storeId);
        return new WorkStatusPolicy.Grace(settings.lateGraceMinutes(), settings.earlyLeaveGraceMinutes());
    }

    private static void validatePeriod(LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > MAX_PERIOD_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "조회 기간은 1~" + MAX_PERIOD_DAYS + "일이어야 합니다.");
        }
    }
}
