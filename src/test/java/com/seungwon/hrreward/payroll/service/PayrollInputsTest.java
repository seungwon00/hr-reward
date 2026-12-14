package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.attendance.domain.WorkStatus;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.payroll.domain.ScheduledShift;
import com.seungwon.hrreward.payroll.domain.WorkedShift;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 근무 항목 → 계산 엔진 입력 변환 (DB 없음)
class PayrollInputsTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);

    @Test
    @DisplayName("퇴근 완료: 초를 버린 반영 출퇴근, 휴게 = 체류 - 실근무, 일정은 출근으로")
    void completedShift() {
        WorkItemResponse item = item(1L, "2026-12-14T09:00", "2026-12-14T18:00", 60,
                "2026-12-14T08:55:30", "2026-12-14T18:00:45", WorkStatus.COMPLETED, 485L);

        PayrollInputs.Converted converted = PayrollInputs.from(List.of(item), DECEMBER);

        assertThat(converted.worked()).containsExactly(WorkedShift.completed(LocalDate.of(2026, 12, 14),
                at("2026-12-14T08:55"), at("2026-12-14T18:00"), 60));
        assertThat(converted.scheduled()).containsExactly(
                new ScheduledShift(LocalDate.of(2026, 12, 14), 480, ScheduledShift.Attendance.ATTENDED));
    }

    @Test
    @DisplayName("자정을 넘는 근무는 일정 시작일에 귀속")
    void overnightAttributedToStartDay() {
        WorkItemResponse item = item(1L, "2026-12-31T22:00", "2027-01-01T03:00", 0,
                "2026-12-31T22:00", "2027-01-01T03:00", WorkStatus.COMPLETED, 300L);

        assertThat(PayrollInputs.from(List.of(item), DECEMBER).worked().getFirst().attributedDate())
                .isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    @DisplayName("일정이 있는 퇴근 누락은 일정 종료까지 추정")
    void missingClockOutEstimatedToScheduleEnd() {
        WorkItemResponse item = item(1L, "2026-12-14T09:00", "2026-12-14T18:00", 60,
                "2026-12-14T09:00", null, WorkStatus.MISSING_CLOCK_OUT, null);

        PayrollInputs.Converted converted = PayrollInputs.from(List.of(item), DECEMBER);

        assertThat(converted.worked()).singleElement().satisfies(shift -> {
            assertThat(shift.end()).isEqualTo(at("2026-12-14T18:00"));
            assertThat(shift.workMinutes()).isEqualTo(480);
            assertThat(shift.estimated()).isTrue();
        });
        assertThat(converted.unscheduledMissingClockOuts()).isZero();
    }

    @Test
    @DisplayName("일정 외 퇴근 누락은 0시간, 그 달 귀속 건만 경고 건수로 센다")
    void unscheduledMissingClockOutCountedOnlyInMonth() {
        WorkItemResponse inMonth = item(null, null, null, null,
                "2026-12-10T10:00", null, WorkStatus.MISSING_CLOCK_OUT, null);
        WorkItemResponse previousMonth = item(null, null, null, null,
                "2026-11-30T10:00", null, WorkStatus.MISSING_CLOCK_OUT, null);

        PayrollInputs.Converted converted = PayrollInputs.from(List.of(inMonth, previousMonth), DECEMBER);

        assertThat(converted.worked()).isEmpty();
        assertThat(converted.scheduled()).isEmpty();
        assertThat(converted.unscheduledMissingClockOuts()).isEqualTo(1);
    }

    @Test
    @DisplayName("결근·출근 전은 일한 시간 없이 주휴 판정용 일정만, 근무 중은 일정은 출근으로 보고 시간은 빼둔다")
    void absentUpcomingWorking() {
        WorkItemResponse absent = item(1L, "2026-12-14T09:00", "2026-12-14T13:00", 0,
                null, null, WorkStatus.ABSENT, null);
        WorkItemResponse upcoming = item(2L, "2026-12-15T09:00", "2026-12-15T13:00", 0,
                null, null, WorkStatus.BEFORE_WORK, null);
        WorkItemResponse working = item(3L, "2026-12-16T09:00", "2026-12-16T13:00", 0,
                "2026-12-16T09:00", null, WorkStatus.WORKING, null);

        PayrollInputs.Converted converted = PayrollInputs.from(List.of(absent, upcoming, working), DECEMBER);

        assertThat(converted.worked()).isEmpty();
        assertThat(converted.scheduled()).extracting(ScheduledShift::attendance).containsExactly(
                ScheduledShift.Attendance.ABSENT, ScheduledShift.Attendance.UPCOMING, ScheduledShift.Attendance.ATTENDED);
    }

    private static WorkItemResponse item(Long scheduleId, String start, String end, Integer breakMinutes,
                                         String clockIn, String clockOut, WorkStatus status, Long workMinutes) {
        return new WorkItemResponse(scheduleId, clockIn == null ? null : 10L, 7L, "직원",
                start == null ? null : at(start), end == null ? null : at(end), breakMinutes,
                clockIn == null ? null : at(clockIn), clockOut == null ? null : at(clockOut), status,
                false, false, scheduleId == null, workMinutes, null, null, null, false, false, null);
    }

    private static LocalDateTime at(String value) {
        return LocalDateTime.parse(value);
    }
}
