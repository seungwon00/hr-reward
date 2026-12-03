package com.seungwon.hrreward.closing.service;

import com.seungwon.hrreward.closing.repository.AttendanceClosingRepository;
import com.seungwon.hrreward.schedule.service.ClosedPeriodChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * schedule 도메인이 정의한 포트의 구현. AttendanceClosingService가 (AttendanceService를 거쳐) ScheduleService에 의존하므로,
 * 여기서는 저장소만 써서 빈 순환 의존이 생기지 않게 한다.
 */
@Component
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttendanceClosedPeriodChecker implements ClosedPeriodChecker {

    private final AttendanceClosingRepository closingRepository;

    @Override
    public boolean isClosed(Long storeId, LocalDate from, LocalDate to) {
        return closingRepository.existsActiveOverlapping(storeId, from, to);
    }
}
