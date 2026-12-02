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
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ScheduleService {

    static final int MAX_PERIOD_DAYS = 31;

    private final WorkScheduleRepository scheduleRepository;
    private final StoreMemberService storeMemberService;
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
     */
    @Transactional
    public ScheduleResponse create(Long storeId, ScheduleCreateRequest request) {
        StoreMember member = storeMemberService.lockActiveMember(storeId, request.memberId());
        WorkSchedule schedule = WorkSchedule.create(member, request.startAt(), request.endAt(), request.breakMinutes());
        requireNoOverlap(member.getId(), null, schedule.getStartAt(), schedule.getEndAt());
        return ScheduleResponse.from(scheduleRepository.save(schedule));
    }

    @Transactional
    public ScheduleResponse update(Long storeId, Long scheduleId, ScheduleUpdateRequest request) {
        WorkSchedule schedule = findSchedule(storeId, scheduleId);
        storeMemberService.lockActiveMember(storeId, schedule.getMember().getId());
        schedule.reschedule(request.startAt(), request.endAt(), request.breakMinutes());
        requireNoOverlap(schedule.getMember().getId(), schedule.getId(), schedule.getStartAt(), schedule.getEndAt());
        return ScheduleResponse.from(schedule);
    }

    @Transactional
    public void delete(Long storeId, Long scheduleId) {
        scheduleRepository.delete(findSchedule(storeId, scheduleId));
    }

    /**
     * weekStart(월요일) 주로 그 전 주 일정을 같은 요일·시각으로 복사한다.
     * ACTIVE가 아닌 직원의 일정과, 대상 주의 기존 근무와 겹치는 일정은 건너뛰고 개수만 알려 준다.
     * 직원 행을 id 순으로 먼저 잠가(최신 상태로 읽힘) 개별 등록·퇴사 처리와 직렬화한다.
     */
    @Transactional
    public ScheduleCopyResponse copyPreviousWeek(Long storeId, LocalDate weekStart) {
        if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "weekStart는 월요일이어야 합니다.");
        }
        LocalDateTime targetFrom = weekStart.atStartOfDay();
        LocalDateTime sourceFrom = targetFrom.minusDays(7);

        storeMemberService.lockMembers(storeId, scheduleRepository.findMemberIds(storeId, sourceFrom, targetFrom));
        int created = 0;
        int skipped = 0;
        for (WorkSchedule source : scheduleRepository.findByStoreWithMember(storeId, sourceFrom, targetFrom)) {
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

    // 퇴사(LEFT) 시 아직 시작하지 않은 일정을 지운다. 퇴사 처리와 같은 트랜잭션에서 동기로 실행된다
    @EventListener
    @Transactional
    public void handleMemberLeft(StoreMemberLeftEvent event) {
        scheduleRepository.deleteNotStarted(event.memberId(), LocalDateTime.now(clock));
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
