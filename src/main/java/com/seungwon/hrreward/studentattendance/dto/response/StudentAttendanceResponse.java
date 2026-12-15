package com.seungwon.hrreward.studentattendance.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;

/**
 * 학생 한 명의 한 달 출석 (달력).
 *
 * @param visits   그달 방문 원본·수정 시각 (원장·실장만, 강사는 null)
 * @param holidays 그달 휴원·휴강 (학원 전체 또는 이 학생이 수강한 반)
 */
public record StudentAttendanceResponse(Long studentId, String name, YearMonth month, List<CalendarSession> sessions,
                                        List<StudentVisitResponse> visits, List<HolidayRef> holidays) {

    public record CalendarSession(LocalDate date, Long scheduleId, Long classId, String className,
                                  LocalTime startTime, LocalTime endTime, SessionAttendance attendance) {
    }

    public record HolidayRef(LocalDate date, Long classId, String className, String reason) {
    }
}
