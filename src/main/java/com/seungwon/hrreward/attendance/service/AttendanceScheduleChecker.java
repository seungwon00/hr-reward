package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.repository.AttendanceCorrectionRequestRepository;
import com.seungwon.hrreward.attendance.repository.AttendanceRecordRepository;
import com.seungwon.hrreward.schedule.service.ScheduleAttendanceChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * schedule 도메인이 정의한 포트의 구현. AttendanceService가 ScheduleService에 의존하므로,
 * 여기서는 ScheduleService를 쓰지 않고 저장소만 써서 빈 순환 의존이 생기지 않게 한다.
 * 무효 처리된 기록과 수정(추가) 요청도 일정을 가리키므로(FK) 연결된 것으로 센다 → 일정을 바꾸거나 지울 수 없다
 */
@Component
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttendanceScheduleChecker implements ScheduleAttendanceChecker {

    private final AttendanceRecordRepository recordRepository;
    private final AttendanceCorrectionRequestRepository requestRepository;

    @Override
    public boolean hasAttendance(Long scheduleId) {
        return recordRepository.existsByScheduleId(scheduleId) || requestRepository.existsByScheduleId(scheduleId);
    }

    @Override
    public Set<Long> scheduleIdsWithAttendance(Collection<Long> scheduleIds) {
        if (scheduleIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> linked = new HashSet<>(recordRepository.findLinkedScheduleIds(scheduleIds));
        linked.addAll(requestRepository.findLinkedScheduleIds(scheduleIds));
        return linked;
    }
}
