package com.seungwon.hrreward.studentpoint;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.studentpoint.service.StudentPointService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 출석 적립·취소, 태블릿 결과 포인트, 수동 지급·차감, 교환·교환 취소 환불 (설계 academy.md 5.4·5.5).
// 매일 15:00~16:00 수업, 규칙 "간식": 출석 3번마다 100점. 오늘은 2027-03-02(화)
class StudentPointTest extends StudentPointApiTestSupport {

    @Autowired
    private StudentPointService pointService;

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
        attendanceRule(storeId, owner, "간식", 3, 100);
    }

    @Test
    void thirdAttendanceEarnsOnceAndTheTabletShowsIt() throws Exception {
        now("2027-03-02T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.earned").value(0))
                .andExpect(jsonPath("$.points.balance").value(0))
                .andExpect(jsonPath("$.points.nextReward.ruleName").value("간식"))
                .andExpect(jsonPath("$.points.nextReward.remaining").value(2));
        now("2027-03-03T15:00:00");
        tap(tablet, minjun.pin()).andExpect(jsonPath("$.points.nextReward.remaining").value(1));
        now("2027-03-04T15:00:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.points.earned").value(100))
                .andExpect(jsonPath("$.points.balance").value(100))
                .andExpect(jsonPath("$.points.nextReward.remaining").value(3));

        // 같은 날 하원은 출석 횟수를 늘리지 않는다
        now("2027-03-04T16:00:00");
        tap(tablet, minjun.pin()).andExpect(jsonPath("$.action").value("CHECK_OUT"))
                .andExpect(jsonPath("$.points.earned").value(0));

        assertThat(ledgerRows(minjun.studentId(), "EARN_RULE")).isEqualTo(1);
        assertThat(balance(minjun.studentId())).isEqualTo(100).isEqualTo(ledgerSum(minjun.studentId()));
        assertThat(jdbcTemplate.queryForObject("SELECT award_key FROM student_point_ledger WHERE type = 'EARN_RULE'",
                String.class)).endsWith(":2027-03:1");
    }

    @Test
    void reconcilingTwiceAwardsOnce() throws Exception {
        attendDays(3);

        pointService.reconcileAttendance(storeId, minjun.studentId(), LocalDate.parse("2027-03-04"), null);
        pointService.reconcileAttendance(storeId, minjun.studentId(), LocalDate.parse("2027-03-04"), null);

        assertThat(ledgerRows(minjun.studentId(), "EARN_RULE")).isEqualTo(1);
        assertThat(balance(minjun.studentId())).isEqualTo(100);
    }

    @Test
    void concurrentReconcilesAwardOnce() throws Exception {
        attendDays(3);
        jdbcTemplate.update("DELETE FROM student_point_ledger");
        jdbcTemplate.update("UPDATE students SET point_balance = 0");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<?>> runs = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                runs.add(pool.submit(() -> {
                    start.await();
                    pointService.reconcileAttendance(storeId, minjun.studentId(), LocalDate.parse("2027-03-04"), null);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> run : runs) {
                run.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(ledgerRows(minjun.studentId(), "EARN_RULE")).isEqualTo(1);
        assertThat(balance(minjun.studentId())).isEqualTo(100);
    }

    @Test
    void voidingAVisitReversesTheLatestAwardAndReEarningUsesANewKey() throws Exception {
        attendDays(3);
        Long lastVisit = jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM student_visits WHERE student_id = ?", Long.class, minjun.studentId());

        now("2027-03-04T18:00:00");
        postAs(owner, base(storeId) + "/student-visits/" + lastVisit + "/void").andExpect(status().isOk());
        assertThat(ledgerRows(minjun.studentId(), "REVERSAL")).isEqualTo(1);
        assertThat(balance(minjun.studentId())).isZero();

        // 다시 셋째 출석이 되면 다시 적립 (같은 키는 쓸 수 없어 #2)
        postAs(owner, base(storeId) + "/student-visits", """
                {"studentId":%d,"checkInAt":"2027-03-04T14:58:00","checkOutAt":"2027-03-04T16:00:00"}
                """.formatted(minjun.studentId())).andExpect(status().isCreated());
        assertThat(balance(minjun.studentId())).isEqualTo(100).isEqualTo(ledgerSum(minjun.studentId()));
        assertThat(jdbcTemplate.queryForList("SELECT award_key FROM student_point_ledger WHERE type = 'EARN_RULE' ORDER BY id",
                String.class)).satisfiesExactly(k -> assertThat(k).endsWith(":1"), k -> assertThat(k).endsWith(":1#2"));
    }

    @Test
    void excusingTheDayAlsoReversesTheAward() throws Exception {
        attendDays(3);
        String classBody = getAs(owner, studentsUrl(storeId) + "/" + minjun.studentId() + "/attendance?month=2027-03")
                .andReturn().getResponse().getContentAsString();
        Long scheduleId = ((Number) JsonPath.read(classBody, "$.sessions[2].scheduleId")).longValue();

        putAs(owner, base(storeId) + "/student-session-marks", """
                {"studentId":%d,"scheduleId":%d,"date":"2027-03-04","type":"EXCUSED"}
                """.formatted(minjun.studentId(), scheduleId)).andExpect(status().isOk());

        assertThat(balance(minjun.studentId())).isZero();
    }

    @Test
    void tabletHidesPointsWhenTheAcademyTurnsThemOff() throws Exception {
        putAs(owner, base(storeId) + "/academy-settings", """
                {"studentLateGraceMinutes":5,"studentEarlyLeaveGraceMinutes":5,"pinLength":4,
                 "kioskShowPoints":false,"retentionDaysAfterLeave":365}
                """).andExpect(status().isOk());

        tap(tablet, minjun.pin()).andExpect(status().isOk()).andExpect(jsonPath("$.points").value(nullValue()));
    }

    @Test
    void manualAdjustNeedsAReasonAndMayGoNegative() throws Exception {
        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":30,\"memo\":\" \"}").andExpect(status().isBadRequest());

        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":30,\"memo\":\"발표 칭찬\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(30));
        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":-80,\"memo\":\"잘못 준 것 정정\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(-50))
                .andExpect(jsonPath("$.ledger", hasSize(2)))
                .andExpect(jsonPath("$.ledger[0].type").value("ADJUST"))
                .andExpect(jsonPath("$.ledger[1].type").value("EARN_MANUAL"));
    }

    @Test
    void exchangeNeedsEnoughPointsAndCancellingRefunds() throws Exception {
        Long item = exchangeItem(storeId, owner, "과자 1봉", 100);
        postAs(owner, exchangeUrl(), "{\"itemId\":" + item + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("B001"));

        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":100,\"memo\":\"칭찬\"}").andExpect(status().isOk());
        String coupon = postAs(owner, exchangeUrl(), "{\"itemId\":" + item + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentId").value(minjun.studentId()))
                .andExpect(jsonPath("$.studentName").value("김민준"))
                .andExpect(jsonPath("$.memberId").value(nullValue()))
                .andExpect(jsonPath("$.source").value("EXCHANGE"))
                .andExpect(jsonPath("$.name").value("과자 1봉"))
                .andReturn().getResponse().getContentAsString();
        Long couponId = ((Number) JsonPath.read(coupon, "$.couponId")).longValue();
        assertThat(balance(minjun.studentId())).isZero();

        // 쿠폰 관리 지급 내역에는 보이지만 거기서 취소되지는 않는다 (환불 없이 취소되면 안 된다)
        getAs(owner, base(storeId) + "/coupons")
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].studentName").value("김민준"));
        postAs(owner, base(storeId) + "/coupons/" + couponId + "/cancel", "{}").andExpect(status().isNotFound());

        // 취소 사유는 쿠폰에 저장되고, 포인트 내역의 환불 줄에도 붙는다
        postAs(owner, pointsUrl().replace("/points", "/coupons/" + couponId + "/cancel"), "{\"reason\":\"잘못 교환\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100))
                .andExpect(jsonPath("$.coupons[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$.coupons[0].cancelReason").value("잘못 교환"))
                .andExpect(jsonPath("$.ledger[0].type").value("REVERSAL"))
                .andExpect(jsonPath("$.ledger[0].cancelReason").value("잘못 교환"))
                .andExpect(jsonPath("$.ledger[1].type").value("SPEND_EXCHANGE"))
                .andExpect(jsonPath("$.ledger[1].cancelReason").value(nullValue()));
        assertThat(balance(minjun.studentId())).isEqualTo(100).isEqualTo(ledgerSum(minjun.studentId()));
        // 두 번 취소할 수 없다
        postAs(owner, pointsUrl().replace("/points", "/coupons/" + couponId + "/cancel"), "{}")
                .andExpect(status().isConflict());
    }

    @Test
    void cancellingWithoutAReasonLeavesTheRefundLineWithoutOne() throws Exception {
        Long item = exchangeItem(storeId, owner, "과자 1봉", 50);
        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":50,\"memo\":\"칭찬\"}").andExpect(status().isOk());
        Long couponId = ((Number) JsonPath.read(postAs(owner, exchangeUrl(), "{\"itemId\":" + item + "}")
                .andReturn().getResponse().getContentAsString(), "$.couponId")).longValue();

        postAs(owner, pointsUrl().replace("/points", "/coupons/" + couponId + "/cancel"), "{\"reason\":\"  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ledger[0].type").value("REVERSAL"))
                .andExpect(jsonPath("$.ledger[0].cancelReason").value(nullValue()));
    }

    @Test
    void issuedListShowsStudentCouponsAndFiltersByRecipient() throws Exception {
        Long teacher = createUser();
        Long teacherMemberId = addActiveEmployee(storeId, owner, teacher);
        Long template = ((Number) JsonPath.read(postAs(owner, base(storeId) + "/coupon-templates",
                "{\"name\":\"음료\",\"validDays\":7}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.templateId")).longValue();
        postAs(owner, base(storeId) + "/coupons",
                "{\"templateId\":" + template + ",\"memberIds\":[" + teacherMemberId + "],\"quantity\":1}")
                .andExpect(status().isCreated());
        Long item = exchangeItem(storeId, owner, "과자 1봉", 50);
        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":50,\"memo\":\"칭찬\"}").andExpect(status().isOk());
        postAs(owner, exchangeUrl(), "{\"itemId\":" + item + "}").andExpect(status().isCreated());

        getAs(owner, base(storeId) + "/coupons").andExpect(jsonPath("$.items", hasSize(2)));
        getAs(owner, base(storeId) + "/coupons?studentId=" + minjun.studentId())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].studentName").value("김민준"))
                .andExpect(jsonPath("$.items[0].memberName").value(nullValue()));
        getAs(owner, base(storeId) + "/coupons?memberId=" + teacherMemberId)
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].memberId").value(teacherMemberId))
                .andExpect(jsonPath("$.items[0].studentId").value(nullValue()));
        getAs(owner, base(storeId) + "/coupons?status=AVAILABLE&studentId=" + minjun.studentId())
                .andExpect(jsonPath("$.items", hasSize(1)));

        // 다른 학원의 학생 id로는 아무것도 안 나온다
        Long otherOwner = createUser();
        Long otherStore = createAcademy(otherOwner);
        getAs(otherOwner, base(otherStore) + "/coupons?studentId=" + minjun.studentId())
                .andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void exchangedCouponIsRedeemedWithItsCode() throws Exception {
        Long item = exchangeItem(storeId, owner, "과자 1봉", 50);
        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":50,\"memo\":\"칭찬\"}").andExpect(status().isOk());
        String code = JsonPath.read(postAs(owner, exchangeUrl(), "{\"itemId\":" + item + "}")
                .andReturn().getResponse().getContentAsString(), "$.code");

        postAs(owner, base(storeId) + "/coupons/redeem", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("USED"));
    }

    @Test
    void negativeBalanceBlocksExchangeAndInactiveItemsCannotBeExchanged() throws Exception {
        Long item = exchangeItem(storeId, owner, "과자 1봉", 10);
        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":-5,\"memo\":\"정정\"}").andExpect(status().isOk());
        postAs(owner, exchangeUrl(), "{\"itemId\":" + item + "}").andExpect(jsonPath("$.code").value("B001"));

        postAs(owner, pointsUrl() + "/adjust", "{\"amount\":100,\"memo\":\"칭찬\"}").andExpect(status().isOk());
        postAs(owner, base(storeId) + "/point-exchange-items/" + item + "/deactivate").andExpect(status().isOk());
        postAs(owner, exchangeUrl(), "{\"itemId\":" + item + "}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("B003"));
    }

    @Test
    void studentListAndProgress() throws Exception {
        attendDays(2);

        getAs(owner, base(storeId) + "/student-points")
                .andExpect(jsonPath("$[0].name").value("김민준")).andExpect(jsonPath("$[0].balance").value(0));
        getAs(owner, pointsUrl())
                .andExpect(jsonPath("$.progress[0].name").value("간식"))
                .andExpect(jsonPath("$.progress[0].count").value(2))
                .andExpect(jsonPath("$.progress[0].remaining").value(1));
    }

    @Test
    void teachersCannotManagePoints() throws Exception {
        Long teacher = createUser();
        addActiveEmployee(storeId, owner, teacher);

        getAs(teacher, base(storeId) + "/student-reward-rules").andExpect(status().isForbidden());
        postAs(teacher, pointsUrl() + "/adjust", "{\"amount\":30,\"memo\":\"칭찬\"}").andExpect(status().isForbidden());
    }

    @Test
    void ruleShapeIsFixedAfterCreation() throws Exception {
        Long perfect = createRule(storeId, owner, """
                {"name":"개근","metric":"PERFECT_MONTH","threshold":5,"period":"ALL","points":300}
                """);
        getAs(owner, base(storeId) + "/student-reward-rules")
                .andExpect(jsonPath("$[1].ruleId").value(perfect))
                .andExpect(jsonPath("$[1].threshold").value(1))
                .andExpect(jsonPath("$[1].period").value("MONTH"));
        patchAs(owner, base(storeId) + "/student-reward-rules/" + perfect, "{\"name\":\"한 달 개근\",\"points\":500}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.points").value(500));
    }

    // 3/2부터 n일 동안 매일 15:00 등원 (하원 안 함 → 다음 PIN 때 하원 누락으로 닫힘)
    private void attendDays(int days) throws Exception {
        for (int i = 0; i < days; i++) {
            now(LocalDate.parse("2027-03-02").plusDays(i) + "T15:00:00");
            tap(tablet, minjun.pin()).andExpect(status().isOk());
        }
    }

    private String pointsUrl() {
        return studentsUrl(storeId) + "/" + minjun.studentId() + "/points";
    }

    private String exchangeUrl() {
        return studentsUrl(storeId) + "/" + minjun.studentId() + "/exchanges";
    }
}
