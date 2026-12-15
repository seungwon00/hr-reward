package com.seungwon.hrreward.studentattendance.domain;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 수업 2027-03-02(화) 15:00~16:00, 지각·조퇴 허용 5분
class StudentSessionPolicyTest {

    private static final LocalDateTime START = at("15:00");
    private static final LocalDateTime END = at("16:00");
    private static final LocalDateTime AFTER = at("18:00");

    @Nested
    class WithoutVisits {

        @Test
        void beforeStartIsUpcoming() {
            assertThat(evaluate(List.of(), at("14:59")).status()).isEqualTo(SessionStatus.UPCOMING);
        }

        @Test
        void duringClassIsNotArrivedYet() {
            assertThat(evaluate(List.of(), at("15:00")).status()).isEqualTo(SessionStatus.NOT_ARRIVED);
            assertThat(evaluate(List.of(), at("15:59")).status()).isEqualTo(SessionStatus.NOT_ARRIVED);
        }

        @Test
        void afterEndIsAbsent() {
            assertThat(evaluate(List.of(), at("16:00")).status()).isEqualTo(SessionStatus.ABSENT);
        }
    }

    @ParameterizedTest(name = "등원 {0} → 지각 {1}")
    @CsvSource({"14:00, false", "15:00, false", "15:05, false", "15:05:59, false", "15:06, true", "15:59, true"})
    void lateBoundaryIsStartPlusGrace(String checkIn, boolean late) {
        SessionOutcome outcome = evaluate(List.of(closed(checkIn, "16:00")), AFTER);

        assertThat(outcome.late()).isEqualTo(late);
        assertThat(outcome.status()).isEqualTo(late ? SessionStatus.LATE : SessionStatus.PRESENT);
    }

    @ParameterizedTest(name = "하원 {0} → 조퇴 {1}")
    @CsvSource({"15:54, true", "15:55, false", "16:00, false", "17:00, false"})
    void earlyLeaveBoundaryIsEndMinusGrace(String checkOut, boolean early) {
        SessionOutcome outcome = evaluate(List.of(closed("14:50", checkOut)), AFTER);

        assertThat(outcome.earlyLeave()).isEqualTo(early);
        assertThat(outcome.status()).isEqualTo(early ? SessionStatus.EARLY_LEAVE : SessionStatus.PRESENT);
    }

    @Test
    void lateAndEarlyLeaveTogether() {
        SessionOutcome outcome = evaluate(List.of(closed("15:20", "15:30")), AFTER);

        assertThat(outcome.status()).isEqualTo(SessionStatus.LATE);
        assertThat(outcome.late()).isTrue();
        assertThat(outcome.earlyLeave()).isTrue();
    }

    @ParameterizedTest(name = "등원 {0} 하원 {1} → 연결 {2}")
    @CsvSource({
            "13:30, 13:59, false",  // 시작 60분 전보다 먼저 하원
            "13:30, 14:00, true",   // 시작 60분 전에 걸침
            "14:00, 14:30, true",   // 수업 전에만 있었다 (조퇴)
            "15:59, 17:00, true",   // 끝나기 직전 등원
            "16:00, 17:00, false",  // 수업이 끝난 뒤 등원 → 결석
    })
    void visitConnectsWhenItOverlapsTheWindow(String checkIn, String checkOut, boolean connected) {
        SessionOutcome outcome = evaluate(List.of(closed(checkIn, checkOut)), AFTER);

        assertThat(outcome.status() != SessionStatus.ABSENT).isEqualTo(connected);
    }

    @Test
    void stepOutInTheMiddleUsesFirstCheckInAndLastCheckOut() {
        SessionOutcome outcome = evaluate(List.of(closed("15:30", "16:10"), closed("14:55", "15:20")), AFTER);

        assertThat(outcome.status()).isEqualTo(SessionStatus.PRESENT);
        assertThat(outcome.firstCheckIn()).isEqualTo(at("14:55"));
        assertThat(outcome.lastCheckOut()).isEqualTo(at("16:10"));
    }

    @Test
    void oneVisitCoversBackToBackClasses() {
        List<VisitSpan> visits = List.of(closed("14:55", "17:05"));

        assertThat(StudentSessionPolicy.evaluate(at("15:00"), at("16:00"), visits, null, 5, 5, AFTER).status())
                .isEqualTo(SessionStatus.PRESENT);
        assertThat(StudentSessionPolicy.evaluate(at("16:00"), at("17:00"), visits, null, 5, 5, AFTER).status())
                .isEqualTo(SessionStatus.PRESENT);
    }

    @Test
    void stillInsideDuringClassIsInClass() {
        SessionOutcome early = evaluate(List.of(open("14:30")), at("14:40"));
        SessionOutcome late = evaluate(List.of(open("15:10")), at("15:30"));

        assertThat(early.status()).isEqualTo(SessionStatus.IN_CLASS);
        assertThat(late.status()).isEqualTo(SessionStatus.IN_CLASS);
        assertThat(late.late()).isTrue();
    }

    @Test
    void arrivingMoreThanAnHourEarlyIsNotYetConnected() {
        assertThat(evaluate(List.of(open("13:30")), at("13:50")).status()).isEqualTo(SessionStatus.UPCOMING);
        assertThat(evaluate(List.of(open("13:30")), at("14:00")).status()).isEqualTo(SessionStatus.IN_CLASS);
    }

    @Test
    void stillInsideAfterClassEndsIsPresent() {
        SessionOutcome outcome = evaluate(List.of(open("14:55")), at("16:30"));

        assertThat(outcome.status()).isEqualTo(SessionStatus.PRESENT);
        assertThat(outcome.missingCheckOut()).isFalse();
    }

    @Test
    void noCheckOutByTheEndOfTheDayIsPresentWithMissingCheckOut() {
        VisitSpan forgot = open("14:55");

        // 같은 날 23:59까지는 아직 안에 있는 것으로 본다
        assertThat(evaluate(List.of(forgot), at("23:59")).missingCheckOut()).isFalse();
        SessionOutcome nextDay = evaluate(List.of(forgot), at("23:59").plusMinutes(1));
        assertThat(nextDay.status()).isEqualTo(SessionStatus.PRESENT);
        assertThat(nextDay.missingCheckOut()).isTrue();
        assertThat(nextDay.earlyLeave()).isFalse();
        assertThat(nextDay.lastCheckOut()).isNull();
    }

    @Test
    void visitClosedAsMissedCountsAndIsNotEarlyLeave() {
        SessionOutcome outcome = evaluate(List.of(new VisitSpan(at("15:02"), null, true)), AFTER);

        assertThat(outcome.status()).isEqualTo(SessionStatus.PRESENT);
        assertThat(outcome.missingCheckOut()).isTrue();
    }

    @Test
    void forgottenVisitFromAnotherDayDoesNotCoverThisClass() {
        VisitSpan yesterday = new VisitSpan(at("15:00").minusDays(1), null, false);

        assertThat(evaluate(List.of(yesterday), AFTER).status()).isEqualTo(SessionStatus.ABSENT);
    }

    @Test
    void excusedWinsOverAbsenceAndLateness() {
        assertThat(evaluate(List.of(), SessionMarkType.EXCUSED, AFTER).status()).isEqualTo(SessionStatus.EXCUSED);
        SessionOutcome late = evaluate(List.of(closed("15:30", "16:00")), SessionMarkType.EXCUSED, AFTER);
        assertThat(late.status()).isEqualTo(SessionStatus.EXCUSED);
        assertThat(late.late()).isFalse();
    }

    @Test
    void presentOverrideCountsWithoutVisit() {
        assertThat(evaluate(List.of(), SessionMarkType.PRESENT_OVERRIDE, AFTER).status())
                .isEqualTo(SessionStatus.PRESENT_OVERRIDE);
    }

    @Test
    void secondsAreIgnored() {
        // 15:05:59 등원은 15:05로 본다 (지각 아님), 15:54:59 하원은 15:54 (조퇴)
        SessionOutcome outcome = evaluate(List.of(new VisitSpan(at("15:05:59"), at("15:54:59"), false)), AFTER);

        assertThat(outcome.late()).isFalse();
        assertThat(outcome.earlyLeave()).isTrue();
    }

    private static SessionOutcome evaluate(List<VisitSpan> visits, LocalDateTime now) {
        return evaluate(visits, null, now);
    }

    private static SessionOutcome evaluate(List<VisitSpan> visits, SessionMarkType mark, LocalDateTime now) {
        return StudentSessionPolicy.evaluate(START, END, visits, mark, 5, 5, now);
    }

    private static VisitSpan closed(String in, String out) {
        return new VisitSpan(at(in), at(out), false);
    }

    private static VisitSpan open(String in) {
        return new VisitSpan(at(in), null, false);
    }

    private static LocalDateTime at(String time) {
        return LocalDateTime.parse("2027-03-02T" + (time.length() == 5 ? time + ":00" : time));
    }
}
