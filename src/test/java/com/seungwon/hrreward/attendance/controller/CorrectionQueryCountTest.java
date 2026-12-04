package com.seungwon.hrreward.attendance.controller;

import com.seungwon.hrreward.attendance.CorrectionApiTestSupport;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 근무 목록의 pendingRequest·corrected·managerReviewed와 마감 화면의 corrections가
 * 기록 수와 관계없이 같은 수의 쿼리로 조회되는지 (N+1 방지).
 * 매장 두 곳에 같은 모양의 데이터를 1명분, 4명분 만들고 쿼리 수를 비교한다
 */
class CorrectionQueryCountTest extends CorrectionApiTestSupport {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void enableStatistics() {
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
    }

    private record Fixture(Long owner, Long storeId) {
    }

    @Test
    void workListQueriesDoNotGrowWithRecords() throws Exception {
        Fixture one = fixture(1);
        Fixture four = fixture(4);
        String query = "?from=2030-01-07&to=2030-01-09";

        long oneCount = count(one.owner(), attendancesUrl(one.storeId()) + query, 3);
        long fourCount = count(four.owner(), attendancesUrl(four.storeId()) + query, 12);

        assertThat(fourCount).isEqualTo(oneCount);
    }

    @Test
    void closingCorrectionsQueriesDoNotGrowWithRecords() throws Exception {
        Fixture one = fixture(1);
        Fixture four = fixture(4);

        long oneCount = countClosing(one, 1);
        long fourCount = countClosing(four, 4);

        assertThat(fourCount).isEqualTo(oneCount);
    }

    /**
     * 직원 n명이 각각: 1/7 일정 근무를 고침(수정됨), 1/8 일정에 기록 추가(수정됨, 관리자가 확인),
     * 1/9 일정 외 근무에 승인 대기 요청. 그 뒤 매장을 승인 모드로 둔다
     */
    private Fixture fixture(int employees) throws Exception {
        Long owner = createUser();
        Long storeId = createStore(owner);
        List<Long> users = new ArrayList<>();
        List<Long> members = new ArrayList<>();
        for (int i = 0; i < employees; i++) {
            Long user = createUser();
            users.add(user);
            members.add(addActiveEmployee(storeId, owner, user));
        }
        List<Long> absentSchedules = new ArrayList<>();
        List<Long> scheduled = new ArrayList<>();
        List<Long> unscheduled = new ArrayList<>();
        for (int i = 0; i < employees; i++) {
            createSchedule(owner, storeId, members.get(i), "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
            absentSchedules.add(createSchedule(owner, storeId, members.get(i), "2030-01-08T09:00:00",
                    "2030-01-08T18:00:00", 60));
            scheduled.add(punch(users.get(i), storeId, "2030-01-07T09:10:00", "2030-01-07T18:00:00"));
            unscheduled.add(punch(users.get(i), storeId, "2030-01-09T10:00:00", "2030-01-09T12:00:00"));
        }
        now("2030-02-05T12:00:00");
        for (int i = 0; i < employees; i++) {
            correct(users.get(i), storeId, scheduled.get(i), "2030-01-07T09:00:00", "2030-01-07T18:00:00",
                    "WRONG_TIME").andExpect(jsonPath("$.result").value("APPLIED"));
            add(owner, storeId, members.get(i), absentSchedules.get(i), "2030-01-08T09:00:00",
                    "2030-01-08T18:00:00").andExpect(status().isCreated());
        }
        setCorrectionMode(owner, storeId, "APPROVAL");
        for (int i = 0; i < employees; i++) {
            correct(users.get(i), storeId, unscheduled.get(i), "2030-01-09T09:30:00", "2030-01-09T12:00:00")
                    .andExpect(jsonPath("$.result").value("PENDING"));
        }
        return new Fixture(owner, storeId);
    }

    private long count(Long userId, String url, int expectedItems) throws Exception {
        statistics.clear();
        getAs(userId, url)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(expectedItems))
                .andExpect(jsonPath("$[0].corrected").value(true))
                // 정렬상 마지막은 1/9 일정 외 근무(대기 요청 있음)
                .andExpect(jsonPath("$[-1].pendingRequest.requestId").exists());
        return statistics.getPrepareStatementCount();
    }

    // 직원 한 명당 수정된 기록 2건(고친 기록, 추가한 기록)과 대기 요청 1건
    private long countClosing(Fixture fixture, int employees) throws Exception {
        statistics.clear();
        getAs(fixture.owner(), closingsUrl(fixture.storeId()) + "/2030-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.corrections.length()").value(employees * 2))
                .andExpect(jsonPath("$.corrections[0].correctedByName").exists())
                .andExpect(jsonPath("$.pendingCorrectionCount").value(employees));
        return statistics.getPrepareStatementCount();
    }
}
