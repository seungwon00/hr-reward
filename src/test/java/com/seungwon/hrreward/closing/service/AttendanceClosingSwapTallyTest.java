package com.seungwon.hrreward.closing.service;

import com.seungwon.hrreward.attendance.domain.WorkStatus;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.closing.domain.AttendanceTally;
import com.seungwon.hrreward.shiftswap.dto.response.TakenSwapResponse;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// 마감 집계의 대타 건수 (보냄·받음·완료). A=1, B=2, C=3
class AttendanceClosingSwapTallyTest {

    private static final Long A = 1L;
    private static final Long B = 2L;
    private static final Long C = 3L;

    @Test
    void senderWithoutAnyWorkStillGetsARow() {
        // A의 일정 10을 B가 받아 퇴근까지 마쳤다
        Map<Long, AttendanceTally> tallies = AttendanceClosingService.tally(
                List.of(item(10L, B, WorkStatus.COMPLETED)),
                List.of(new TakenSwapResponse(10L, A, B)));

        assertThat(tallies).containsOnlyKeys(A, B);
        assertThat(swaps(tallies.get(A))).isEqualTo(new AttendanceTally.Swaps(1, 0, 0));
        assertThat(tallies.get(A).scheduleCount()).isZero();
        assertThat(swaps(tallies.get(B))).isEqualTo(new AttendanceTally.Swaps(0, 1, 1));
        assertThat(tallies.get(B).scheduleCount()).isEqualTo(1);
    }

    @Test
    void onlyCompletedShiftCountsAsCovered() {
        Map<Long, AttendanceTally> tallies = AttendanceClosingService.tally(
                List.of(item(10L, B, WorkStatus.MISSING_CLOCK_OUT), item(11L, C, WorkStatus.ABSENT)),
                List.of(new TakenSwapResponse(10L, A, B), new TakenSwapResponse(11L, A, C)));

        assertThat(swaps(tallies.get(A))).isEqualTo(new AttendanceTally.Swaps(2, 0, 0));
        assertThat(swaps(tallies.get(B))).isEqualTo(new AttendanceTally.Swaps(0, 1, 0));
        assertThat(swaps(tallies.get(C))).isEqualTo(new AttendanceTally.Swaps(0, 1, 0));
    }

    @Test
    void chainedSwapCoversOnlyForTheLastTaker() {
        // A → B → C: 둘 다 확정, 실제로 일한 C만 완료
        Map<Long, AttendanceTally> tallies = AttendanceClosingService.tally(
                List.of(item(10L, C, WorkStatus.COMPLETED)),
                List.of(new TakenSwapResponse(10L, A, B), new TakenSwapResponse(10L, B, C)));

        assertThat(swaps(tallies.get(A))).isEqualTo(new AttendanceTally.Swaps(1, 0, 0));
        assertThat(swaps(tallies.get(B))).isEqualTo(new AttendanceTally.Swaps(1, 1, 0));
        assertThat(swaps(tallies.get(C))).isEqualTo(new AttendanceTally.Swaps(0, 1, 1));
    }

    @Test
    void takingBackOwnShiftIsNotCovered() {
        // A → B → A: A가 자기 근무를 되받아 마친 것은 대타 완료가 아니다
        Map<Long, AttendanceTally> tallies = AttendanceClosingService.tally(
                List.of(item(10L, A, WorkStatus.COMPLETED)),
                List.of(new TakenSwapResponse(10L, A, B), new TakenSwapResponse(10L, B, A)));

        assertThat(swaps(tallies.get(A))).isEqualTo(new AttendanceTally.Swaps(1, 1, 0));
        assertThat(swaps(tallies.get(B))).isEqualTo(new AttendanceTally.Swaps(1, 1, 0));
    }

    @Test
    void noSwapsMeansZeroCounts() {
        Map<Long, AttendanceTally> tallies = AttendanceClosingService.tally(
                List.of(item(10L, A, WorkStatus.COMPLETED), item(null, B, WorkStatus.COMPLETED)), List.of());

        assertThat(tallies).containsOnlyKeys(A, B);
        assertThat(swaps(tallies.get(A))).isEqualTo(AttendanceTally.Swaps.NONE);
        assertThat(tallies.get(B).unscheduledCount()).isEqualTo(1);
    }

    private static AttendanceTally.Swaps swaps(AttendanceTally tally) {
        return new AttendanceTally.Swaps(tally.swapSentCount(), tally.swapTakenCount(), tally.swapCoveredCount());
    }

    private static WorkItemResponse item(Long scheduleId, Long memberId, WorkStatus status) {
        LocalDateTime start = LocalDateTime.parse("2030-01-07T09:00:00");
        boolean clockedIn = status == WorkStatus.COMPLETED || status == WorkStatus.MISSING_CLOCK_OUT;
        return new WorkItemResponse(scheduleId, clockedIn ? 100L : null, memberId, "직원",
                scheduleId != null ? start : null, scheduleId != null ? start.plusHours(9) : null, 60,
                clockedIn ? start : null, status == WorkStatus.COMPLETED ? start.plusHours(9) : null, status,
                false, false, scheduleId == null, status == WorkStatus.COMPLETED ? 480L : null,
                null, null, null, false, false, null);
    }
}
