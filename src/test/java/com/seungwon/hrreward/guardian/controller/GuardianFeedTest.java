package com.seungwon.hrreward.guardian.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보호자 앱 안 알림 (설계 6.4): 자녀의 등원·하원·포인트를 최근 것부터, 안 읽음 = 연결의 last_seen_at
// (본 적 없으면 연결 시각) 뒤. 무효 처리한 방문·연결 안 된 아이는 없다. 30개씩, (시각, 종류, id) 복합 커서로 다음 쪽.
// 포인트 원장 시각(created_at, JPA Auditing)도 앱 시계를 따르므로 JVM 시간대가 UTC여도 등원 시각과 순서가 맞다
class GuardianFeedTest extends GuardianApiTestSupport {

    private Long owner;
    private Long storeId;
    private Pupil minjun;
    private Pupil seoyeon;
    private String tablet;
    private Long guardian;

    @BeforeEach
    void setUpChild() throws Exception {
        owner = createUser();
        storeId = createAcademy(owner);
        Long classId = createDailyClass(storeId, owner, "수학");
        attendanceRule(storeId, owner, "출석 1번", 1, 10);
        minjun = registerPupil(storeId, owner, "김민준", classId);
        seoyeon = registerPupil(storeId, owner, "이서연", classId);
        tablet = pairedDevice(storeId, owner);
        guardian = linkedGuardian(storeId, owner, minjun.studentId()); // 10:00에 연결
    }

    @Test
    void checkInPointsAndCheckOutAreUnreadUntilSeen() throws Exception {
        attendToday();

        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.items[0].type").value("CHECK_OUT"))
                .andExpect(jsonPath("$.items[0].occurredAt").value(TODAY + "T16:05:00"))
                .andExpect(jsonPath("$.items[1].type").value("POINTS"))
                .andExpect(jsonPath("$.items[1].amount").value(10))
                .andExpect(jsonPath("$.items[1].ledgerType").value("EARN_RULE"))
                .andExpect(jsonPath("$.items[2].type").value("CHECK_IN"))
                .andExpect(jsonPath("$.items[2].studentName").value("김민준"))
                .andExpect(jsonPath("$.items[*].unread").value(everyItem(is(true))))
                .andExpect(jsonPath("$.unreadCount").value(3))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
        getAs(guardian, GUARDIAN + "/children").andExpect(jsonPath("$[0].unreadCount").value(3));

        now(TODAY + "T16:00:00"); // 하원 전에 읽었다
        postAs(guardian, GUARDIAN + "/feed/seen").andExpect(status().isNoContent());
        now(TODAY + "T16:30:00");

        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].unread").value(true))
                .andExpect(jsonPath("$.items[1].unread").value(false))
                .andExpect(jsonPath("$.items[2].unread").value(false));
    }

    // 유출된 코드로 연결한 사람이 지난 기록을 한꺼번에 보지 못하게: 피드·안 읽음은 연결한 뒤의 일만 (달력·포인트 내역은 전체)
    @Test
    void onlyEventsAfterLinkingAreInTheFeed() throws Exception {
        attendToday();
        now(TODAY + "T17:00:00");
        Long late = linkedGuardian(storeId, owner, minjun.studentId());

        getAs(late, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.unreadCount").value(0));
        getAs(late, GUARDIAN + "/children").andExpect(jsonPath("$[0].unreadCount").value(0));
        getAs(late, childUrl(minjun.studentId()) + "/points").andExpect(jsonPath("$.ledger", hasSize(1)));
        getAs(late, childUrl(minjun.studentId()) + "/attendance?month=2027-03")
                .andExpect(jsonPath("$.visits", hasSize(1)));

        now("2027-03-03T14:55:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        getAs(late, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].type").value("POINTS"))
                .andExpect(jsonPath("$.items[1].type").value("CHECK_IN"))
                .andExpect(jsonPath("$.items[1].occurredAt").value("2027-03-03T14:55:00"))
                .andExpect(jsonPath("$.unreadCount").value(2));
    }

    @Test
    void voidedVisitsAndOtherChildrenAreNotInTheFeed() throws Exception {
        now(TODAY + "T14:55:00");
        tap(tablet, seoyeon.pin()).andExpect(status().isOk());
        now(TODAY + "T18:00:00");
        String body = postAs(owner, base(storeId) + "/student-visits", """
                {"studentId":%d,"checkInAt":"%sT17:00:00","checkOutAt":"%sT17:30:00"}
                """.formatted(minjun.studentId(), TODAY, TODAY))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long visitId = ((Number) JsonPath.read(body, "$.visitId")).longValue();
        postAs(owner, base(storeId) + "/student-visits/" + visitId + "/void").andExpect(status().isOk());

        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    void thirtyItemsPerPage() throws Exception {
        LocalDateTime start = LocalDateTime.parse(TODAY + "T11:00:00");
        for (int i = 0; i < 35; i++) {
            jdbcTemplate.update("""
                    INSERT INTO student_point_ledger (store_id, student_id, amount, type, memo, created_by, created_at)
                    VALUES (?, ?, 1, 'EARN_MANUAL', '칭찬', ?, ?)
                    """, storeId, minjun.studentId(), owner, start.plusMinutes(i));
        }
        now(TODAY + "T12:00:00");

        String body = getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(30)))
                .andExpect(jsonPath("$.items[0].occurredAt").value(TODAY + "T11:34:00"))
                .andExpect(jsonPath("$.items[0].memo").value("칭찬"))
                .andExpect(jsonPath("$.nextCursor").value(startsWith(TODAY + "T11:05_POINTS_")))
                .andExpect(jsonPath("$.unreadCount").value(35))
                .andReturn().getResponse().getContentAsString();
        getAs(guardian, GUARDIAN + "/feed?cursor=" + JsonPath.read(body, "$.nextCursor"))
                .andExpect(jsonPath("$.items", hasSize(5)))
                .andExpect(jsonPath("$.items[0].occurredAt").value(TODAY + "T11:04:00"))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void itemsAtTheSameTimeAreNotLostAtAPageBoundary() throws Exception {
        LocalDateTime same = LocalDateTime.parse(TODAY + "T11:00:00");
        for (int i = 0; i < 34; i++) {
            jdbcTemplate.update("""
                    INSERT INTO student_point_ledger (store_id, student_id, amount, type, memo, created_by, created_at)
                    VALUES (?, ?, 1, 'EARN_MANUAL', ?, ?, ?)
                    """, storeId, minjun.studentId(), "칭찬 " + i, owner, same);
        }
        // 같은 시각의 등원 (다른 표라 id가 겹칠 수 있다: 종류까지 커서에 넣는다)
        jdbcTemplate.update("""
                INSERT INTO student_visits (store_id, student_id, check_in_at, effective_check_in_at, source,
                                            presence_method, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'MANUAL', 'MANUAL', ?, NOW(6), NOW(6))
                """, storeId, minjun.studentId(), same, same, owner);
        now(TODAY + "T12:00:00");

        String first = getAs(guardian, GUARDIAN + "/feed").andExpect(jsonPath("$.items", hasSize(30)))
                .andReturn().getResponse().getContentAsString();
        String second = getAs(guardian, GUARDIAN + "/feed?cursor=" + JsonPath.read(first, "$.nextCursor"))
                .andExpect(jsonPath("$.items", hasSize(5)))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        List<String> memos = new ArrayList<>(JsonPath.<List<String>>read(first, "$.items[?(@.type == 'POINTS')].memo"));
        memos.addAll(JsonPath.read(second, "$.items[?(@.type == 'POINTS')].memo"));
        assertThat(memos).hasSize(34).doesNotHaveDuplicates();
        assertThat(JsonPath.<List<String>>read(second, "$.items[*].type")).last().isEqualTo("CHECK_IN");
    }

    @Test
    void badCursorIs400() throws Exception {
        getAs(guardian, GUARDIAN + "/feed?cursor=nope").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
    }

    // 테스트 JVM은 운영 서버처럼 UTC로 돈다 (build.gradle). 원장 시각이 9시간 앞서 찍히면 등원보다 뒤로 밀린다
    @Test
    void orderHoldsWhenTheJvmRunsInUtc() throws Exception {
        assertThat(TimeZone.getDefault().getID()).isEqualTo("UTC");
        attendToday();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT created_at FROM student_point_ledger WHERE student_id = ?", LocalDateTime.class,
                minjun.studentId())).isEqualTo(TODAY + "T14:55:00");
        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items[0].type").value("CHECK_OUT"))
                .andExpect(jsonPath("$.items[1].type").value("POINTS"))
                .andExpect(jsonPath("$.items[1].occurredAt").value(TODAY + "T14:55:00"))
                .andExpect(jsonPath("$.items[2].type").value("CHECK_IN"))
                .andExpect(jsonPath("$.items[2].occurredAt").value(TODAY + "T14:55:00"));
    }

    // 김민준: 14:55 등원(같은 시각 포인트 적립 — 같은 시각이면 적립이 위), 16:05 하원
    private void attendToday() throws Exception {
        now(TODAY + "T14:55:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        now(TODAY + "T16:05:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
    }
}
