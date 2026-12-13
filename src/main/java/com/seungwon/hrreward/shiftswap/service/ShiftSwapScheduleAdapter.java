package com.seungwon.hrreward.shiftswap.service;

import com.seungwon.hrreward.schedule.dto.response.ScheduleSwapResponse;
import com.seungwon.hrreward.schedule.service.ScheduleSwaps;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapCancelReason;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapRequest;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapStatus;
import com.seungwon.hrreward.shiftswap.repository.ShiftSwapRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// 일정(ScheduleService)이 쓰는 대타 포트 구현. 일정 쪽이 그 일정의 담당자 행을 잠근 상태에서 부른다
@Component
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ShiftSwapScheduleAdapter implements ScheduleSwaps {

    private final ShiftSwapRequestRepository requestRepository;
    private final Clock clock;

    @Override
    public Map<Long, ScheduleSwapResponse> findActive(Collection<Long> scheduleIds) {
        Map<Long, ScheduleSwapResponse> result = new HashMap<>();
        if (scheduleIds.isEmpty()) {
            return result;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        // 최근 요청부터: 열린 요청(시작 전)이 있으면 그것, 없으면 지금 담당자가 받은 확정 요청
        for (ShiftSwapRequest request : requestRepository.findOpenOrTaken(scheduleIds)) {
            Long scheduleId = request.getSchedule().getId();
            if (result.containsKey(scheduleId) || !isActive(request, now)) {
                continue;
            }
            result.put(scheduleId, new ScheduleSwapResponse(request.getId(), request.getStatus().name(),
                    request.getOriginalMember().getId(), request.getOriginalMember().getUser().getName()));
        }
        return result;
    }

    // 확정 요청은 받은 사람이 아직 담당자일 때만 (그 뒤 다시 올려 다른 사람이 받았으면 마지막 확정이 보인다)
    private static boolean isActive(ShiftSwapRequest request, LocalDateTime now) {
        if (request.getStatus() == ShiftSwapStatus.OPEN) {
            return request.effectiveStatus(now) == ShiftSwapStatus.OPEN;
        }
        return request.getTakerMember().getId().equals(request.getSchedule().getMember().getId());
    }

    @Override
    public Map<Long, Long> findOriginalMembers(Collection<Long> scheduleIds) {
        Map<Long, Long> result = new HashMap<>();
        if (scheduleIds.isEmpty()) {
            return result;
        }
        for (Object[] row : requestRepository.findTakenOriginals(scheduleIds)) {
            result.putIfAbsent((Long) row[0], (Long) row[1]);
        }
        return result;
    }

    @Override
    @Transactional
    public void beforeScheduleUpdated(Long scheduleId) {
        requestRepository.cancelOpen(List.of(scheduleId), ShiftSwapCancelReason.SCHEDULE_CHANGED,
                LocalDateTime.now(clock));
    }

    @Override
    @Transactional
    public void beforeSchedulesDeleted(Collection<Long> scheduleIds, boolean memberLeft) {
        LocalDateTime now = LocalDateTime.now(clock);
        requestRepository.cancelOpen(scheduleIds,
                memberLeft ? ShiftSwapCancelReason.MEMBER_LEFT : ShiftSwapCancelReason.SCHEDULE_DELETED, now);
        requestRepository.detachSchedules(scheduleIds, now);
    }
}
