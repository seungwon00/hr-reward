package com.seungwon.hrreward.guardian.dto.response;

import com.seungwon.hrreward.studentattendance.domain.SessionStatus;
import com.seungwon.hrreward.studentattendance.dto.response.StudentAttendanceResponse;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;

/**
 * 보호자가 보는 자녀의 한 달: 회차별 판정 + 등원·하원 시각.
 * 원장용 응답에서 원장 메모(사유 결석 메모 등)·처리 기록 id·무효 처리한 방문·입력 경로는 뺀다
 */
public record ChildAttendanceResponse(Long studentId, String name, YearMonth month, List<Session> sessions,
                                      List<Visit> visits, List<Holiday> holidays) {

    public record Session(LocalDate date, String className, LocalTime startTime, LocalTime endTime,
                          SessionStatus status, boolean late, boolean earlyLeave, boolean missingCheckOut,
                          LocalDateTime checkInAt, LocalDateTime checkOutAt) {
    }

    public record Visit(LocalDateTime checkInAt, LocalDateTime checkOutAt) {
    }

    public record Holiday(LocalDate date, String className, String reason) {
    }

    public static ChildAttendanceResponse from(StudentAttendanceResponse r) {
        return new ChildAttendanceResponse(r.studentId(), r.name(), r.month(),
                r.sessions().stream().map(s -> new Session(s.date(), s.className(), s.startTime(), s.endTime(),
                        s.attendance().status(), s.attendance().late(), s.attendance().earlyLeave(),
                        s.attendance().missingCheckOut(), s.attendance().checkInAt(), s.attendance().checkOutAt()))
                        .toList(),
                // 무효 처리한 방문은 판정에 쓰지 않으므로 보호자에게도 보이지 않는다
                r.visits().stream().filter(v -> !v.voided())
                        .map(v -> new Visit(v.effectiveCheckInAt(), v.effectiveCheckOutAt())).toList(),
                r.holidays().stream().map(h -> new Holiday(h.date(), h.className(), h.reason())).toList());
    }
}
