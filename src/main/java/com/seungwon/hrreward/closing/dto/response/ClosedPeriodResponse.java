package com.seungwon.hrreward.closing.dto.response;

import com.seungwon.hrreward.closing.domain.AttendanceClosing;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

// 달력 자물쇠 표시용 활성 마감
public record ClosedPeriodResponse(YearMonth yearMonth, LocalDate periodStart, LocalDate periodEnd,
                                   LocalDateTime closedAt) {

    public static ClosedPeriodResponse from(AttendanceClosing closing) {
        return new ClosedPeriodResponse(closing.getMonth(), closing.getPeriodStart(), closing.getPeriodEnd(),
                closing.getClosedAt());
    }
}
