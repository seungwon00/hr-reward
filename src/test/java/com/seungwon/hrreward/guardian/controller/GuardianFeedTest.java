package com.seungwon.hrreward.guardian.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 보호자 앱 안 알림 (설계 6.4): 자녀의 등원·하원·포인트를 최근 것부터, 안 읽음 = 연결의 last_seen_at
// (본 적 없으면 연결 시각) 뒤. 무효 처리한 방문·연결 안 된 아이는 없다. 30개씩, nextBefore로 다음 쪽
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
                .andExpect(jsonPath("$.nextBefore").value(nullValue()));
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

    @Test
    void eventsBeforeLinkingAreAlreadyRead() throws Exception {
        attendToday();
        now(TODAY + "T17:00:00");
        Long late = linkedGuardian(storeId, owner, minjun.studentId());

        getAs(late, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(3)))
                .andExpect(jsonPath("$.unreadCount").value(0));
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

        getAs(guardian, GUARDIAN + "/feed")
                .andExpect(jsonPath("$.items", hasSize(30)))
                .andExpect(jsonPath("$.items[0].occurredAt").value(TODAY + "T11:34:00"))
                .andExpect(jsonPath("$.items[0].memo").value("칭찬"))
                .andExpect(jsonPath("$.nextBefore").value(TODAY + "T11:05:00"))
                .andExpect(jsonPath("$.unreadCount").value(35));
        getAs(guardian, GUARDIAN + "/feed?before=" + TODAY + "T11:05:00")
                .andExpect(jsonPath("$.items", hasSize(5)))
                .andExpect(jsonPath("$.items[0].occurredAt").value(TODAY + "T11:04:00"))
                .andExpect(jsonPath("$.nextBefore").value(nullValue()));
    }

    // 김민준: 14:55 등원(포인트 적립), 16:05 하원. 포인트 원장 시각은 DB 감사 시각이라 테스트 시계에 맞춘다
    private void attendToday() throws Exception {
        now(TODAY + "T14:55:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
        jdbcTemplate.update("UPDATE student_point_ledger SET created_at = ? WHERE student_id = ?",
                LocalDateTime.parse(TODAY + "T14:56:00"), minjun.studentId());
        now(TODAY + "T16:05:00");
        tap(tablet, minjun.pin()).andExpect(status().isOk());
    }
}
