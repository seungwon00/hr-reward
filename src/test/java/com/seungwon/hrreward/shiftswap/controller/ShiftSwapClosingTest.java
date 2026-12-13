package com.seungwon.hrreward.shiftswap.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.shiftswap.ShiftSwapApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 대타 × 월 마감·보상 (PR 1b). 2030년 1월, 2030-01-07은 월요일. 대타는 1/2에 올리고 받는다.
 * 직원 id 순: A < B < C (사장님은 일정이 없어 마감 행이 없다)
 */
class ShiftSwapClosingTest extends ShiftSwapApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long a;
    private Long b;
    private Long c;
    private Long memberA;
    private Long memberB;
    private Long memberC;
    private Long templateId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        a = createUser();
        b = createUser();
        c = createUser();
        memberA = addActiveEmployee(storeId, owner, a);
        memberB = addActiveEmployee(storeId, owner, b);
        memberC = addActiveEmployee(storeId, owner, c);
        now("2030-01-02T10:00:00");
        templateId = idOf(postAs(owner, "/api/v1/stores/" + storeId + "/coupon-templates",
                "{\"name\":\"음료 1잔 무료\",\"validDays\":7}"), "$.templateId");
    }

    @Test
    void closingSnapshotsSwapCountsListsHistoryAndExpiresOpenRequests() throws Exception {
        createRule("SHIFT_COVER", "대타 보상", "\"minCoverCount\":1");
        // A는 1월 근무를 모두 넘겼다: 1/7 → B (퇴근까지 마침), 1/8 → C (퇴근 누락), 1/12 → B (받은 뒤 일정 삭제)
        Long covered = shiftOf(memberA, "2030-01-07");
        Long missing = shiftOf(memberA, "2030-01-08");
        Long deleted = shiftOf(memberA, "2030-01-12");
        Long coveredSwap = openAndTake(a, covered, b);
        openAndTake(a, missing, c);
        openAndTake(a, deleted, b);
        deleteAs(owner, schedulesUrl(storeId) + "/" + deleted).andExpect(status().isNoContent());
        // B의 1/10은 아무도 안 받아 시작 시각에 만료, B의 1/11은 C가 받았다가 되돌림
        Long expiring = shiftOf(memberB, "2030-01-10");
        Long expiringSwap = openSwapOk(b, storeId, expiring);
        Long reverted = shiftOf(memberB, "2030-01-11");
        Long revertedSwap = openAndTake(b, reverted, c);
        revert(owner, storeId, revertedSwap).andExpect(status().isOk());

        work(b, "2030-01-07", true);
        work(c, "2030-01-08", false);
        work(b, "2030-01-10", true);
        work(b, "2030-01-11", true);

        // 2월 근무의 열린 요청은 마감 대상이 아니다
        now("2030-02-01T07:00:00");
        Long february = shiftOf(memberA, "2030-02-05");
        Long februarySwap = openSwapOk(a, storeId, february);

        // 마감 전 미리보기도 같은 건수
        getAs(owner, closingsUrl() + "/2030-01")
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.summaries[*].memberId").value(contains(
                        memberA.intValue(), memberB.intValue(), memberC.intValue())))
                .andExpect(jsonPath("$.summaries[0].swapSentCount").value(2));
        assertThat(statusOf(expiringSwap)).isEqualTo("OPEN");

        close("2030-01")
                .andExpect(status().isCreated())
                // A: 근무 0건이어도 보낸 대타가 있어 행이 생긴다. 삭제된 일정의 대타는 세지 않는다
                .andExpect(jsonPath("$.summaries[0].memberId").value(memberA))
                .andExpect(jsonPath("$.summaries[0].scheduleCount").value(0))
                .andExpect(jsonPath("$.summaries[0].swapSentCount").value(2))
                .andExpect(jsonPath("$.summaries[0].swapTakenCount").value(0))
                .andExpect(jsonPath("$.summaries[0].swapCoveredCount").value(0))
                // B: 받은 1/7을 마침. 만료·되돌린 것은 보낸 건수가 아니다
                .andExpect(jsonPath("$.summaries[1].scheduleCount").value(3))
                .andExpect(jsonPath("$.summaries[1].swapSentCount").value(0))
                .andExpect(jsonPath("$.summaries[1].swapTakenCount").value(1))
                .andExpect(jsonPath("$.summaries[1].swapCoveredCount").value(1))
                // C: 받은 1/8을 퇴근 누락 → 완료 아님. 되돌린 1/11은 받은 건수가 아니다
                .andExpect(jsonPath("$.summaries[2].swapTakenCount").value(1))
                .andExpect(jsonPath("$.summaries[2].swapCoveredCount").value(0))
                // 그 달 확정·되돌린 내역 (근무 시작순, 삭제된 일정도 스냅샷 시간으로)
                .andExpect(jsonPath("$.swaps[*].shiftStartAt").value(contains("2030-01-07T09:00:00",
                        "2030-01-08T09:00:00", "2030-01-11T09:00:00", "2030-01-12T09:00:00")))
                .andExpect(jsonPath("$.swaps[*].status").value(contains("TAKEN", "TAKEN", "REVERTED", "TAKEN")))
                .andExpect(jsonPath("$.swaps[0].swapId").value(coveredSwap))
                .andExpect(jsonPath("$.swaps[0].takerMemberId").value(memberB))
                .andExpect(jsonPath("$.swaps[3].scheduleId").value(nullValue()))
                // 대타 보상: 퇴근까지 마친 B만
                .andExpect(jsonPath("$.rewards.pending").value(1));

        // 열린 요청은 마감 때 EXPIRED로 확정, 만료 시각은 근무 시작 시각
        assertThat(statusOf(expiringSwap)).isEqualTo("EXPIRED");
        assertThat(jdbcTemplate.queryForObject("SELECT expired_at FROM shift_swap_requests WHERE id = ?",
                LocalDateTime.class, expiringSwap)).isEqualTo("2030-01-10T09:00:00");
        assertThat(statusOf(februarySwap)).isEqualTo("OPEN");

        // 스냅샷에 저장된 값
        List<Integer> stored = jdbcTemplate.queryForList("""
                SELECT swap_sent_count FROM attendance_closing_summaries ORDER BY store_member_id""", Integer.class);
        assertThat(stored).containsExactly(2, 0, 0);
        getAs(owner, closingsUrl() + "/2030-01/rewards")
                .andExpect(jsonPath("$.groups[0].ruleType").value("SHIFT_COVER"))
                .andExpect(jsonPath("$.groups[0].minCoverCount").value(1))
                .andExpect(jsonPath("$.groups[0].candidates[0].memberId").value(memberB))
                .andExpect(jsonPath("$.groups[0].candidates[0].swapCoveredCount").value(1));
        assertThat(jdbcTemplate.queryForObject("SELECT min_cover_count FROM reward_candidates", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void perfectAttendanceCountsCurrentAssigneeSchedules() throws Exception {
        createRule("PERFECT_ATTENDANCE", "개근 보상", "\"minScheduleCount\":3");
        // A는 4건 중 2건을 넘겨 일정이 2건 → 최소 3회 미달. 넘긴 근무는 결근이 아니다
        shiftOf(memberA, "2030-01-07");
        shiftOf(memberA, "2030-01-08");
        openAndTake(a, shiftOf(memberA, "2030-01-09"), b);
        openAndTake(a, shiftOf(memberA, "2030-01-10"), c);
        // B: 자기 2건 + 받은 1건을 모두 마쳐 3건 개근. C: 받은 근무에 결근해 개근 실패
        shiftOf(memberB, "2030-01-14");
        shiftOf(memberB, "2030-01-15");
        shiftOf(memberC, "2030-01-14");
        shiftOf(memberC, "2030-01-15");

        work(a, "2030-01-07", true);
        work(a, "2030-01-08", true);
        work(b, "2030-01-09", true);
        for (String day : List.of("2030-01-14", "2030-01-15")) {
            work(b, day, true);
            work(c, day, true);
        }

        now("2030-02-01T07:00:00");
        close("2030-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summaries[0].scheduleCount").value(2))
                .andExpect(jsonPath("$.summaries[0].absentCount").value(0))
                .andExpect(jsonPath("$.summaries[1].scheduleCount").value(3))
                .andExpect(jsonPath("$.summaries[2].scheduleCount").value(3))
                .andExpect(jsonPath("$.summaries[2].absentCount").value(1))
                .andExpect(jsonPath("$.rewards.pending").value(1));
        getAs(owner, closingsUrl() + "/2030-01/rewards")
                .andExpect(jsonPath("$.groups[0].candidates.length()").value(1))
                .andExpect(jsonPath("$.groups[0].candidates[0].memberId").value(memberB));
    }

    @Test
    void progressCountsCoveredSwapsThisMonth() throws Exception {
        createRule("SHIFT_COVER", "대타 보상", "\"minCoverCount\":2");
        Long first = shiftOf(memberA, "2030-01-07");
        openAndTake(a, first, b);
        openAndTake(a, shiftOf(memberA, "2030-01-08"), b);

        // 받기만 해서는 0회
        getAs(b, progressUrl())
                .andExpect(jsonPath("$[0].type").value("SHIFT_COVER"))
                .andExpect(jsonPath("$[0].status").value("ON_TRACK"))
                .andExpect(jsonPath("$[0].minCoverCount").value(2))
                .andExpect(jsonPath("$[0].coverCount").value(0))
                .andExpect(jsonPath("$[0].remainingCovers").value(2))
                .andExpect(jsonPath("$[0].minScheduleCount").value(nullValue()));

        work(b, "2030-01-07", true);
        getAs(b, progressUrl())
                .andExpect(jsonPath("$[0].coverCount").value(1))
                .andExpect(jsonPath("$[0].remainingCovers").value(1));

        work(b, "2030-01-08", true);
        getAs(b, progressUrl())
                .andExpect(jsonPath("$[0].status").value("ACHIEVED"))
                .andExpect(jsonPath("$[0].coverCount").value(2))
                .andExpect(jsonPath("$[0].remainingCovers").value(0));
        // 보낸 사람은 0회
        getAs(a, progressUrl()).andExpect(jsonPath("$[0].coverCount").value(0));
    }

    @Test
    void shiftCoverRuleValidation() throws Exception {
        createRule("SHIFT_COVER", "대타 보상", "\"minCoverCount\":31")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("SHIFT_COVER"))
                .andExpect(jsonPath("$.minCoverCount").value(31))
                .andExpect(jsonPath("$.minScheduleCount").value(nullValue()))
                .andExpect(jsonPath("$.minWorkHours").value(nullValue()));
        createRule("SHIFT_COVER", "대타 보상", "\"minCoverCount\":0").andExpect(status().isBadRequest());
        createRule("SHIFT_COVER", "대타 보상", "\"minCoverCount\":32").andExpect(status().isBadRequest());
        // 유형에 맞는 조건이 없으면 거절 (다른 유형의 값은 쓰지 않는다)
        createRule("SHIFT_COVER", "대타 보상", "\"minScheduleCount\":3")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("R004"));
        createRule("PERFECT_ATTENDANCE", "개근 보상", "\"minScheduleCount\":3,\"minCoverCount\":1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.minCoverCount").value(nullValue()));
    }

    // 09:00~18:00 (휴게 60분)
    private Long shiftOf(Long memberId, String day) throws Exception {
        return createSchedule(owner, storeId, memberId, day + "T09:00:00", day + "T18:00:00", 60);
    }

    private Long openAndTake(Long requester, Long scheduleId, Long taker) throws Exception {
        Long swapId = openSwapOk(requester, storeId, scheduleId);
        take(taker, storeId, swapId).andExpect(status().isOk());
        return swapId;
    }

    // 08:55 출근, clockOut이면 18:00 퇴근 (아니면 퇴근 누락)
    private void work(Long userId, String day, boolean clockOut) throws Exception {
        now(day + "T08:55:00");
        clockInOk(userId, storeId);
        if (clockOut) {
            now(day + "T18:00:00");
            clockOut(userId, storeId).andExpect(status().isOk());
        }
    }

    private ResultActions close(String month) throws Exception {
        return postAs(owner, closingsUrl(), "{\"yearMonth\":\"" + month + "\"}");
    }

    private ResultActions createRule(String type, String name, String condition) throws Exception {
        return postAs(owner, "/api/v1/stores/" + storeId + "/reward-rules", "{\"type\":\"" + type + "\",\"name\":\""
                + name + "\"," + condition + ",\"couponTemplateId\":" + templateId + ",\"quantity\":1}");
    }

    private static Long idOf(ResultActions result, String path) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), path)).longValue();
    }

    private String closingsUrl() {
        return "/api/v1/stores/" + storeId + "/attendance-closings";
    }

    private String progressUrl() {
        return "/api/v1/stores/" + storeId + "/rewards/me/progress";
    }
}
