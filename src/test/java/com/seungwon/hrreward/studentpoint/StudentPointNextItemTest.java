package com.seungwon.hrreward.studentpoint;

import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 다음 목표 교환 상품(nextItem): 태블릿 결과·원장 학생 포인트·보호자 자녀 포인트가 같은 값을 받는다.
// 매일 15:00~16:00 수업. 오늘은 2027-03-02(화)
class StudentPointNextItemTest extends GuardianApiTestSupport {

    private Long owner;
    private Long storeId;
    private Pupil minjun;
    private String tablet;

    @BeforeEach
    void setUpAcademy() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        Long classId = createDailyClass(storeId, owner, "수학");
        minjun = registerPupil(storeId, owner, "김민준", classId);
        tablet = pairedDevice(storeId, owner);
    }

    @Test
    void tabletShowsTheNearestItemWithAnAttendanceEstimate() throws Exception {
        attendanceRule(storeId, owner, "출석 1번마다 +10점", 1, 10);
        exchangeItem(storeId, owner, "간식 1개", 30);

        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.earned").value(10))
                .andExpect(jsonPath("$.points.nextReward.points").value(10))
                .andExpect(jsonPath("$.points.nextItem.itemName").value("간식 1개"))
                .andExpect(jsonPath("$.points.nextItem.price").value(30))
                .andExpect(jsonPath("$.points.nextItem.pointsLeft").value(20))
                .andExpect(jsonPath("$.points.nextItem.attendancesLeft").value(2));
    }

    // 브라우저 확인 사례: 3번마다 +10점, 10번마다 +100점(둘 다 달마다 새로), 간식 1개 20점.
    // 오늘 첫 등원(이번 달 1번, 0점) 뒤 3번째(+10)·6번째(+10)까지 5번 더. 평균으로 나누면 2번으로 틀렸다
    @Test
    void attendanceEstimateFollowsWhenRulesActuallyPay() throws Exception {
        attendanceRule(storeId, owner, "출석 3번마다 +10점", 3, 10);
        attendanceRule(storeId, owner, "출석 10번마다 +100점", 10, 100);
        exchangeItem(storeId, owner, "간식 1개", 20);
        Long guardian = linkedGuardian(storeId, owner, minjun.studentId());

        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.balance").value(0))
                .andExpect(jsonPath("$.points.nextItem.pointsLeft").value(20))
                .andExpect(jsonPath("$.points.nextItem.attendancesLeft").value(5));
        getAs(owner, base(storeId) + "/students/" + minjun.studentId() + "/points")
                .andExpect(jsonPath("$.nextItem.attendancesLeft").value(5));
        getAs(guardian, childUrl(minjun.studentId()) + "/points")
                .andExpect(jsonPath("$.nextItem.attendancesLeft").value(5));
    }

    @Test
    void ownerAndGuardianSeeTheSameNextItem() throws Exception {
        exchangeItem(storeId, owner, "간식 1개", 20);
        Long guardian = linkedGuardian(storeId, owner, minjun.studentId());

        getAs(owner, base(storeId) + "/students/" + minjun.studentId() + "/points")
                .andExpect(jsonPath("$.nextItem.itemName").value("간식 1개"))
                .andExpect(jsonPath("$.nextItem.pointsLeft").value(20))
                .andExpect(jsonPath("$.nextItem.attendancesLeft").value(nullValue()));
        getAs(guardian, childUrl(minjun.studentId()) + "/points")
                .andExpect(jsonPath("$.nextItem.itemName").value("간식 1개"))
                .andExpect(jsonPath("$.nextItem.pointsLeft").value(20));
    }

    @Test
    void noItemsLeavesNextItemNull() throws Exception {
        attendanceRule(storeId, owner, "출석 3번마다 +10점", 3, 10);

        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.nextReward.remaining").value(2))
                .andExpect(jsonPath("$.points.nextItem").value(nullValue()));
    }
}
