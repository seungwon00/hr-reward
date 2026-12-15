package com.seungwon.hrreward.student.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 수업 회차 하나 = 요일 시간표 행 × 날짜 (휴원·휴강일 제외). 학생 출석은 회차마다 판정한다 (설계 academy.md 5.2)
 */
public record PlannedSession(Long scheduleId, Long classId, String className, LocalDate date,
                             LocalTime startTime, LocalTime endTime) {

    public LocalDateTime startAt() {
        return date.atTime(startTime);
    }

    public LocalDateTime endAt() {
        return date.atTime(endTime);
    }
}
