package com.seungwon.hrreward.studentpoint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 포인트 횟수에서 열린 방문은 그날 남은 수업에 연결된 것으로 본다 (설계 academy.md 5.4).
// 화요일 15:30~16:30 수업, 규칙 "간식": 출석 1번마다 10점. 오늘은 2027-03-02(화)
class StudentPointEarlyArrivalTest extends StudentPointApiTestSupport {

    private Long owner;
    private Long storeId;
    private Pupil minjun;
    private String tablet;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        Long classId = createClassAt(storeId, owner, "수학", "15:30", "16:30", 2);
        minjun = registerPupil(storeId, owner, "김민준", classId);
        tablet = pairedDevice(storeId, owner);
        attendanceRule(storeId, owner, "간식", 1, 10);
    }

    @Test
    void earlyCheckInEarnsAtOnceWhileTheBoardStillSaysUpcoming() throws Exception {
        now("2027-03-02T13:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.earned").value(10))
                .andExpect(jsonPath("$.points.balance").value(10));

        // 판정은 그대로: 수업 60분 전보다 일찍 와서 아직 수업 전
        getAs(owner, base(storeId) + "/student-attendance/today")
                .andExpect(jsonPath("$.sessions[0].students[0].attendance.status").value("UPCOMING"))
                .andExpect(jsonPath("$.sessions[0].students[0].presence.state").value("IN_ACADEMY"));
    }

    @Test
    void leavingBeforeTheClassWindowReversesTheAward() throws Exception {
        now("2027-03-02T13:00:00");
        tap(tablet, minjun.pin()).andExpect(jsonPath("$.points.earned").value(10));

        now("2027-03-02T13:20:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("CHECK_OUT"))
                .andExpect(jsonPath("$.points.earned").value(0))
                .andExpect(jsonPath("$.points.balance").value(0));

        assertThat(ledgerRows(minjun.studentId(), "REVERSAL")).isEqualTo(1);
        assertThat(balance(minjun.studentId())).isZero().isEqualTo(ledgerSum(minjun.studentId()));
    }

    @Test
    void leavingInsideTheClassWindowKeepsTheAward() throws Exception {
        now("2027-03-02T13:00:00");
        tap(tablet, minjun.pin());

        // 14:30(시작 60분 전) 이후 하원은 수업에 연결된다 (조퇴)
        now("2027-03-02T14:40:00");
        tap(tablet, minjun.pin()).andExpect(jsonPath("$.points.balance").value(10));

        assertThat(ledgerRows(minjun.studentId(), "REVERSAL")).isZero();
    }

    @Test
    void checkInWithinTheWindowEarnsAsBefore() throws Exception {
        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.earned").value(10));

        assertThat(ledgerRows(minjun.studentId(), "EARN_RULE")).isEqualTo(1);
    }

    @Test
    void checkInAfterTodaysClassEndedEarnsNothing() throws Exception {
        now("2027-03-02T17:00:00");
        tap(tablet, minjun.pin()).andExpect(jsonPath("$.points.earned").value(0));
    }
}
