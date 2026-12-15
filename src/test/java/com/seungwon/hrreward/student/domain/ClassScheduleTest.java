package com.seungwon.hrreward.student.domain;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class ClassScheduleTest {

    private final ClassSlot monday = new ClassSlot(DayOfWeek.MONDAY, LocalTime.of(15, 0), LocalTime.of(16, 0));

    @Test
    void endingBeforeADateKeepsItValidUntilTheDayBefore() {
        ClassSchedule schedule = ClassSchedule.create(null, monday, LocalDate.parse("2027-03-01"));

        schedule.endBefore(LocalDate.parse("2027-03-15"));

        assertThat(schedule.getValidTo()).isEqualTo(LocalDate.parse("2027-03-14"));
        assertThat(schedule.isValidOn(LocalDate.parse("2027-03-14"))).isTrue();
        assertThat(schedule.isValidOn(LocalDate.parse("2027-03-15"))).isFalse();
        assertThat(schedule.isValidOn(LocalDate.parse("2027-02-28"))).isFalse();
    }

    @Test
    void alreadyEndedEarlierStaysAsIs() {
        ClassSchedule schedule = ClassSchedule.create(null, monday, LocalDate.parse("2027-03-01"));
        schedule.endBefore(LocalDate.parse("2027-03-10"));

        schedule.endBefore(LocalDate.parse("2027-04-01"));

        assertThat(schedule.getValidTo()).isEqualTo(LocalDate.parse("2027-03-09"));
    }

    @Test
    void scheduleStartingOnOrAfterTheDateIsAFutureRow() {
        ClassSchedule schedule = ClassSchedule.create(null, monday, LocalDate.parse("2027-03-15"));

        assertThat(schedule.startsOnOrAfter(LocalDate.parse("2027-03-15"))).isTrue();
        assertThat(schedule.startsOnOrAfter(LocalDate.parse("2027-03-16"))).isFalse();
        assertThat(schedule.day()).isEqualTo(DayOfWeek.MONDAY);
    }
}
