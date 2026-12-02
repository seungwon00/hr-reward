package com.seungwon.hrreward.attendance.domain;

import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy.Grace;
import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy.Punch;
import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy.Result;
import com.seungwon.hrreward.attendance.domain.WorkStatusPolicy.Shift;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class WorkStatusPolicyTest {

    private static final Grace GRACE = new Grace(5, 5);
    // 월 09:00 ~ 18:00, 휴게 1시간
    private static final Shift DAY = new Shift(at("09:00"), at("18:00"), 60);

    private static LocalDateTime at(String time) {
        return LocalDateTime.parse("2030-01-07T" + (time.length() == 5 ? time + ":00" : time));
    }

    private static Result evaluate(Shift shift, Punch punch, String now) {
        return WorkStatusPolicy.evaluate(shift, punch, at(now));
    }

    private static Punch working(String clockIn) {
        return new Punch(at(clockIn), null, null, GRACE);
    }

    private static Punch done(String clockIn, String clockOut) {
        return new Punch(at(clockIn), at(clockOut), null, GRACE);
    }

    @Nested
    class NotClockedIn {

        @Test
        void beforeEndIsBeforeWork() {
            assertThat(evaluate(DAY, null, "08:00").status()).isEqualTo(WorkStatus.BEFORE_WORK);
            // 시작이 지나도 종료 전이면 아직 결근이 아니다 (늦게라도 오면 지각)
            assertThat(evaluate(DAY, null, "17:59").status()).isEqualTo(WorkStatus.BEFORE_WORK);
        }

        @Test
        void atOrAfterEndIsAbsent() {
            Result result = evaluate(DAY, null, "18:00");

            assertThat(result.status()).isEqualTo(WorkStatus.ABSENT);
            assertThat(result.late()).isFalse();
            assertThat(result.workMinutes()).isNull();
        }
    }

    @Nested
    class Late {

        // 허용 5분: 분 단위로 자른 출근이 09:05까지 정상, 09:06부터 지각
        @ParameterizedTest(name = "{0} → 지각 {1}")
        @CsvSource({"08:30, false", "09:05, false", "09:05:59, false", "09:06, true", "12:00, true"})
        void lateAfterGrace(String clockIn, boolean late) {
            assertThat(evaluate(DAY, working(clockIn), "12:30").late()).isEqualTo(late);
        }

        @Test
        void graceComesFromRecordSnapshot() {
            Result result = WorkStatusPolicy.evaluate(DAY, new Punch(at("09:03"), null, null, new Grace(0, 0)), at("10:00"));

            assertThat(result.late()).isTrue();
        }
    }

    @Nested
    class EarlyLeave {

        // 허용 5분: 17:55부터 정상, 17:54:59는 분 단위로 17:54라 조퇴
        @ParameterizedTest(name = "{0} → 조퇴 {1}")
        @CsvSource({"17:55, false", "17:54:59, true", "18:30, false", "12:00, true"})
        void earlyLeaveBeforeGrace(String clockOut, boolean earlyLeave) {
            assertThat(evaluate(DAY, done("09:00", clockOut), "19:00").earlyLeave()).isEqualTo(earlyLeave);
        }

        @Test
        void lateAndEarlyLeaveCanBothBeTrue() {
            Result result = evaluate(DAY, done("10:00", "15:00"), "19:00");

            assertThat(result.status()).isEqualTo(WorkStatus.COMPLETED);
            assertThat(result.late()).isTrue();
            assertThat(result.earlyLeave()).isTrue();
        }

        @Test
        void workingIsNeverEarlyLeave() {
            assertThat(evaluate(DAY, working("09:00"), "12:00").earlyLeave()).isFalse();
        }
    }

    @Nested
    class MissingClockOut {

        @Test
        void scheduledExpiresSixHoursAfterEnd() {
            assertThat(evaluate(DAY, working("09:00"), "23:59").status()).isEqualTo(WorkStatus.WORKING);
            assertThat(evaluate(DAY, working("09:00"), "23:59:59").status()).isEqualTo(WorkStatus.WORKING);
            assertThat(WorkStatusPolicy.evaluate(DAY, working("09:00"), at("23:59").plusMinutes(1).plusSeconds(1))
                    .status()).isEqualTo(WorkStatus.MISSING_CLOCK_OUT);
        }

        @Test
        void unscheduledExpiresSixteenHoursAfterClockIn() {
            Punch punch = working("09:00");

            assertThat(evaluate(null, punch, "23:59").status()).isEqualTo(WorkStatus.WORKING);
            assertThat(WorkStatusPolicy.evaluate(null, punch, at("09:00").plusHours(16).plusSeconds(1))
                    .status()).isEqualTo(WorkStatus.MISSING_CLOCK_OUT);
        }

        @Test
        void closedBySystemIsMissing() {
            Punch punch = new Punch(at("09:00"), null, at("10:00"), GRACE);

            assertThat(evaluate(DAY, punch, "10:00").status()).isEqualTo(WorkStatus.MISSING_CLOCK_OUT);
        }
    }

    @Nested
    class Unscheduled {

        @Test
        void neverLateOrEarly() {
            Result result = evaluate(null, done("13:00", "14:00"), "15:00");

            assertThat(result.status()).isEqualTo(WorkStatus.COMPLETED);
            assertThat(result.unscheduled()).isTrue();
            assertThat(result.late()).isFalse();
            assertThat(result.earlyLeave()).isFalse();
        }
    }

    @Nested
    class WorkMinutes {

        @Test
        void fullShiftDeductsScheduledBreak() {
            assertThat(evaluate(DAY, done("09:00", "18:00"), "19:00").workMinutes()).isEqualTo(480);
            // 일찍 와서 늦게 가도 일정 휴게만 뺀다 (체류시간 그대로)
            assertThat(evaluate(DAY, done("08:50", "18:20"), "19:00").workMinutes()).isEqualTo(510);
        }

        @Test
        void shortStayDeductsAtMostLegalMinimumForStay() {
            // 12시 조퇴: 체류 3시간 → 휴게를 쓰지 않은 것으로 보고 0분 차감
            assertThat(evaluate(DAY, done("09:00", "12:00"), "19:00").workMinutes()).isEqualTo(180);
            // 15시 조퇴: 체류 6시간 → min(일정 휴게 60, 법정 30) = 30분 차감
            assertThat(evaluate(DAY, done("09:00", "15:00"), "19:00").workMinutes()).isEqualTo(330);
            // 1시간 지각 후 정시 퇴근: 체류 8시간 → min(60, 30) = 30분 차감
            assertThat(evaluate(DAY, done("10:00", "18:00"), "19:00").workMinutes()).isEqualTo(450);
        }

        @Test
        void scheduledBreakSmallerThanLegalIsKept() {
            Shift shortBreak = new Shift(at("09:00"), at("18:00"), 0);

            assertThat(evaluate(shortBreak, done("09:00", "15:00"), "19:00").workMinutes()).isEqualTo(360);
        }

        @Test
        void unscheduledDeductsLegalMinimumForStay() {
            assertThat(evaluate(null, done("09:00", "12:59"), "19:00").workMinutes()).isEqualTo(239);
            assertThat(evaluate(null, done("09:00", "13:00"), "19:00").workMinutes()).isEqualTo(210);
            assertThat(evaluate(null, done("09:00", "17:30"), "19:00").workMinutes()).isEqualTo(450);
        }

        @Test
        void onlyCompletedHasWorkMinutes() {
            assertThat(evaluate(DAY, working("09:00"), "12:00").workMinutes()).isNull();
            assertThat(evaluate(DAY, null, "19:00").workMinutes()).isNull();
        }

        @Test
        void secondsAreIgnored() {
            assertThat(evaluate(null, done("09:00:59", "10:00:01"), "19:00").workMinutes()).isEqualTo(60);
        }
    }

    @Nested
    class LegalBreakTable {

        @ParameterizedTest(name = "근무 길이 {0}분 → {1}분")
        @CsvSource({"239, 0", "240, 30", "480, 30", "509, 30", "510, 60", "720, 60"})
        void minimumForShiftLength(long length, long minimum) {
            assertThat(LegalBreak.minimumForShiftLength(length)).isEqualTo(minimum);
        }
    }
}
