package com.seungwon.hrreward.studentattendance.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DayPresenceTest {

    private static LocalDateTime at(String time) {
        return LocalDateTime.parse("2027-03-02T" + time + ":00");
    }

    @Test
    void noVisitIsNotYet() {
        assertThat(DayPresence.of(List.of(), at("10:00")))
                .isEqualTo(new DayPresence(PresenceState.NOT_YET, null, null));
    }

    @Test
    void openVisitIsInAcademyWithItsCheckIn() {
        // 수업과 상관없이: 새벽에 와도 학원에 있음
        assertThat(DayPresence.of(List.of(new VisitSpan(at("00:07"), null, false)), at("10:00")))
                .isEqualTo(new DayPresence(PresenceState.IN_ACADEMY, at("00:07"), null));
    }

    @Test
    void cameBackAfterLeavingIsInAcademyAgain() {
        List<VisitSpan> visits = List.of(new VisitSpan(at("14:00"), at("14:30"), false),
                new VisitSpan(at("15:10"), null, false));

        assertThat(DayPresence.of(visits, at("15:20")))
                .isEqualTo(new DayPresence(PresenceState.IN_ACADEMY, at("15:10"), null));
    }

    @Test
    void closedVisitsAreLeftWithTheLastCheckOut() {
        List<VisitSpan> visits = List.of(new VisitSpan(at("16:00"), at("17:05"), false),
                new VisitSpan(at("14:00"), at("14:30"), false));

        assertThat(DayPresence.of(visits, at("18:00")))
                .isEqualTo(new DayPresence(PresenceState.LEFT, at("16:00"), at("17:05")));
    }

    @Test
    void visitClosedWithoutCheckOutIsLeftWithoutTime() {
        assertThat(DayPresence.of(List.of(new VisitSpan(at("15:00"), null, true)), at("18:00")))
                .isEqualTo(new DayPresence(PresenceState.LEFT, at("15:00"), null));
    }
}
