package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.studentattendance.domain.StudentAttendanceClosing;
import com.seungwon.hrreward.studentattendance.domain.StudentClosingSummary;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * 학생 월 마감 한 건과 학생별 요약 (목록에서는 summaries가 빈 목록)
 */
public record StudentClosingResponse(Long closingId, YearMonth month, LocalDateTime closedAt, String closedByName,
                                     LocalDateTime cancelledAt, String cancelledByName, List<Summary> summaries) {

    public record Summary(Long studentId, String name, int sessionCount, int attendedCount, int lateCount,
                          int earlyLeaveCount, int absentCount, int excusedCount, int missingCheckOutCount,
                          int attendanceDays, boolean perfect) {

        public static Summary from(StudentClosingSummary s) {
            return new Summary(s.getStudent().getId(), s.getStudent().getName(), s.getSessionCount(),
                    s.getAttendedCount(), s.getLateCount(), s.getEarlyLeaveCount(), s.getAbsentCount(),
                    s.getExcusedCount(), s.getMissingCheckOutCount(), s.getAttendanceDays(), s.isPerfect());
        }
    }

    public static StudentClosingResponse of(StudentAttendanceClosing c, List<Summary> summaries) {
        return new StudentClosingResponse(c.getId(), c.month(), c.getClosedAt(), c.getClosedBy().getName(),
                c.getCancelledAt(), c.getCancelledBy() == null ? null : c.getCancelledBy().getName(), summaries);
    }
}
