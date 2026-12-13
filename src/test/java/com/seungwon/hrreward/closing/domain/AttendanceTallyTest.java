package com.seungwon.hrreward.closing.domain;

import com.seungwon.hrreward.attendance.domain.WorkStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceTallyTest {

    private static final LocalDate D1 = LocalDate.of(2030, 1, 7);
    private static final LocalDate D2 = LocalDate.of(2030, 1, 8);

    @Test
    void countsEachItemKind() {
        AttendanceTally tally = AttendanceTally.of(List.of(
                new AttendanceTally.Item(D1, true, true, WorkStatus.COMPLETED, true, true, 400L),
                new AttendanceTally.Item(D2, true, true, WorkStatus.MISSING_CLOCK_OUT, true, false, null),
                new AttendanceTally.Item(D2, true, false, WorkStatus.ABSENT, false, false, null),
                new AttendanceTally.Item(D2, false, true, WorkStatus.COMPLETED, false, false, 120L)));

        assertThat(tally).isEqualTo(new AttendanceTally(3, 2, 520, 2, 1, 1, 1, 1, 0, 0, 0));
    }

    @Test
    void workDaysCountDistinctDaysWithClockIn() {
        // 분할 근무 두 건과 결근만 있는 날: 출근일은 하루
        AttendanceTally tally = AttendanceTally.of(List.of(
                new AttendanceTally.Item(D1, true, true, WorkStatus.COMPLETED, false, false, 240L),
                new AttendanceTally.Item(D1, true, true, WorkStatus.COMPLETED, false, false, 240L),
                new AttendanceTally.Item(D2, true, false, WorkStatus.ABSENT, false, false, null)));

        assertThat(tally.workDayCount()).isEqualTo(1);
        assertThat(tally.workMinutes()).isEqualTo(480);
    }

    @Test
    void emptyIsAllZero() {
        assertThat(AttendanceTally.of(List.of())).isEqualTo(new AttendanceTally(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
    }
}
