package com.seungwon.hrreward.closing.service;

import com.seungwon.hrreward.closing.repository.AttendanceClosingRepository;
import com.seungwon.hrreward.schedule.service.ClosedPeriodChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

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

    @Override
    public List<Integer> closedMonths(Long storeId, int year) {
        LocalDate first = LocalDate.of(year, 1, 1);
        LocalDate last = LocalDate.of(year, 12, 31);
        return closingRepository.findActiveOverlapping(storeId, first, last).stream()
                .flatMap(c -> monthsOf(c.getPeriodStart(), c.getPeriodEnd()))
                .filter(month -> month.getYear() == year)
                .map(YearMonth::getMonthValue)
                .distinct()
                .sorted()
                .toList();
    }

    private static Stream<YearMonth> monthsOf(LocalDate start, LocalDate end) {
        YearMonth last = YearMonth.from(end);
        return Stream.iterate(YearMonth.from(start), m -> !m.isAfter(last), m -> m.plusMonths(1));
    }
}
