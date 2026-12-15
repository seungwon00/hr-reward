package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClassSlotTest {

    private static ClassSlot slot(DayOfWeek day, String start, String end) {
        return new ClassSlot(day, LocalTime.parse(start), LocalTime.parse(end));
    }

    @Test
    void overlappingTimesOnTheSameDayAreRejected() {
        assertThatThrownBy(() -> ClassSlot.requireNoOverlap(List.of(
                slot(DayOfWeek.MONDAY, "15:00", "16:30"), slot(DayOfWeek.MONDAY, "16:00", "17:00"))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CLASS_SCHEDULE_OVERLAP);
    }

    @Test
    void backToBackOrDifferentDaysAreFine() {
        assertThatCode(() -> ClassSlot.requireNoOverlap(List.of(
                slot(DayOfWeek.MONDAY, "15:00", "16:00"), slot(DayOfWeek.MONDAY, "16:00", "17:00"),
                slot(DayOfWeek.WEDNESDAY, "15:30", "16:30")))).doesNotThrowAnyException();
    }

    @Test
    void endMustBeAfterStart() {
        assertThatThrownBy(() -> slot(DayOfWeek.MONDAY, "16:00", "16:00"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_INPUT);
    }
}
