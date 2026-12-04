package com.seungwon.hrreward.reward.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 2030년 1월 근무 → 2/1 마감 → 보상 후보 계산·검토·승인. 2030-01-07은 월요일
class RewardControllerTest extends AttendanceApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long manager;
    private Long managerMemberId;
    private Long a;
    private Long aMemberId;
    private Long b;
    private Long bMemberId;
    private Long templateId;
    private Long perfectRuleId;
    private Long hoursRuleId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        manager = createUser();
        managerMemberId = addActiveManager(storeId, owner, manager);
        a = createUser();
        aMemberId = addActiveEmployee(storeId, owner, a);
        b = createUser();
        bMemberId = addActiveEmployee(storeId, owner, b);
        now("2030-01-02T10:00:00");
        templateId = id(postAs(owner, "/api/v1/stores/" + storeId + "/coupon-templates",
                "{\"name\":\"음료 1잔 무료\",\"description\":\"아메리카노·라떼 중 1잔\",\"validDays\":7}"), "$.templateId");
        perfectRuleId = id(createRule("PERFECT_ATTENDANCE", "개근 보상", "\"minScheduleCount\":2", 1), "$.ruleId");
        hoursRuleId = id(createRule("WORK_HOURS", "누적 근무 보상", "\"minWorkHours\":8", 2), "$.ruleId");
    }

    /** a: 2회 정상(970분, 개근) / b: 1회 정상 + 1회 지각(955분) / manager: 1회 정상(485분) / owner: 1회 정상 */
    private void januaryWork() throws Exception {
        for (Long member : List.of(aMemberId, bMemberId)) {
            createSchedule(owner, storeId, member, "2030-01-07T09:00:00", "2030-01-07T18:00:00", 60);
            createSchedule(owner, storeId, member, "2030-01-08T09:00:00", "2030-01-08T18:00:00", 60);
        }
        createSchedule(owner, storeId, managerMemberId, "2030-01-09T09:00:00", "2030-01-09T18:00:00", 60);
        createSchedule(owner, storeId, memberIdOf(storeId, owner), "2030-01-09T09:00:00", "2030-01-09T18:00:00", 60);

        shift("2030-01-07", Map.of(a, "08:55", b, "08:55"));
        shift("2030-01-08", Map.of(a, "08:55", b, "09:10"));
        shift("2030-01-09", Map.of(manager, "08:55", owner, "08:55"));
    }

    private void shift(String date, Map<Long, String> clockIns) throws Exception {
        for (var e : clockIns.entrySet()) {
            now(date + "T" + e.getValue() + ":00");
            clockInOk(e.getKey(), storeId);
        }
        now(date + "T18:00:00");
        for (Long user : clockIns.keySet()) {
            clockOut(user, storeId).andExpect(status().isOk());
        }
    }

    @Test
    void closeCalculatesCandidatesAndApprovalIssuesCouponsOnce() throws Exception {
        januaryWork();
        // 월 중 퇴사한 직원은 스냅샷이 LEFT라 후보가 아니다
        Long leaver = createUser();
        Long leaverId = addActiveEmployee(storeId, owner, leaver);
        createSchedule(owner, storeId, leaverId, "2030-01-10T09:00:00", "2030-01-10T18:00:00", 60);
        shift("2030-01-10", Map.of(leaver, "08:55"));
        now("2030-01-20T10:00:00");
        postAs(owner, membersUrl(storeId) + "/" + leaverId + "/resign").andExpect(status().isOk());

        now("2030-02-01T07:00:00");
        close("2030-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rewards.pending").value(4))
                .andExpect(jsonPath("$.cancelable").value(true));

        String rewards = getAs(manager, rewardsUrl("2030-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups.length()").value(2))
                .andExpect(jsonPath("$.groups[0].ruleName").value("개근 보상"))
                .andExpect(jsonPath("$.groups[0].couponName").value("음료 1잔 무료"))
                .andExpect(jsonPath("$.groups[0].candidates.length()").value(1))
                .andExpect(jsonPath("$.groups[0].candidates[0].memberId").value(aMemberId))
                .andExpect(jsonPath("$.groups[0].candidates[0].scheduleCount").value(2))
                // 누적 근무 8시간: 매니저 포함, 사장님·퇴사자 제외 (직원 id 순)
                .andExpect(jsonPath("$.groups[1].minWorkHours").value(8))
                .andExpect(jsonPath("$.groups[1].quantity").value(2))
                .andExpect(jsonPath("$.groups[1].candidates[*].memberId").value(
                        org.hamcrest.Matchers.contains(managerMemberId.intValue(), aMemberId.intValue(), bMemberId.intValue())))
                .andExpect(jsonPath("$.groups[1].candidates[2].workMinutes").value(955))
                .andReturn().getResponse().getContentAsString();
        Long managerCandidate = ((Number) JsonPath.read(rewards, "$.groups[1].candidates[0].candidateId")).longValue();

        // 계산 뒤 쿠폰 종류를 고쳐도 후보 스냅샷으로 지급한다
        putAs(owner, "/api/v1/stores/" + storeId + "/coupon-templates/" + templateId,
                "{\"name\":\"식사 1회 제공\",\"validDays\":30}").andExpect(status().isOk());

        // 개별 제외 → 다시 포함 → 제외
        postAs(owner, candidateUrl(managerCandidate) + "/exclude").andExpect(jsonPath("$.counts.excluded").value(1));
        postAs(owner, candidateUrl(managerCandidate) + "/include").andExpect(jsonPath("$.counts.pending").value(4));
        postAs(owner, candidateUrl(managerCandidate) + "/exclude")
                .andExpect(jsonPath("$.groups[1].candidates[0].status").value("EXCLUDED"))
                .andExpect(jsonPath("$.groups[1].candidates[0].decidedByName").isString());

        // 마감 후 퇴사한 b는 승인할 때 자동 제외
        now("2030-02-02T09:00:00");
        postAs(owner, membersUrl(storeId) + "/" + bMemberId + "/resign").andExpect(status().isOk());
        postAs(owner, rewardsUrl("2030-01") + "/approve")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.approved").value(2))
                .andExpect(jsonPath("$.counts.excluded").value(2))
                .andExpect(jsonPath("$.counts.pending").value(0))
                .andExpect(jsonPath("$.groups[1].candidates[2].status").value("EXCLUDED"))
                .andExpect(jsonPath("$.groups[1].candidates[2].excludeReason").value("퇴사"))
                .andExpect(jsonPath("$.groups[1].candidates[2].decidedByName").value(nullValue()));

        // a: 개근 1장 + 누적 근무 2장. 쿠폰 이름·설명은 계산 시점 스냅샷, 사유는 "1월 {규칙}"
        List<Map<String, Object>> coupons = jdbcTemplate.queryForList("""
                SELECT store_member_id, name, description, source, reason, closing_id, reward_rule_id, reward_candidate_id
                FROM coupons ORDER BY id""");
        assertThat(coupons).hasSize(3).allSatisfy(c -> {
            assertThat(c.get("store_member_id")).isEqualTo(aMemberId);
            assertThat(c.get("name")).isEqualTo("음료 1잔 무료");
            assertThat(c.get("description")).isEqualTo("아메리카노·라떼 중 1잔");
            assertThat(c.get("source")).isEqualTo("RULE");
            assertThat(c.get("closing_id")).isNotNull();
            assertThat(c.get("reward_candidate_id")).isNotNull();
        });
        assertThat(coupons).extracting(c -> c.get("reason"))
                .containsExactlyInAnyOrder("1월 개근 보상", "1월 누적 근무 보상", "1월 누적 근무 보상");
        assertThat(coupons).filteredOn(c -> hoursRuleId.equals(c.get("reward_rule_id"))).hasSize(2);
        getAs(a, "/api/v1/stores/" + storeId + "/coupons/me")
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].source").value("RULE"));

        // 다시 승인해도 추가 지급 없음
        postAs(owner, rewardsUrl("2030-01") + "/approve").andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM coupons", Integer.class)).isEqualTo(3);

        // 보상이 지급된 마감은 취소할 수 없다 (#17), 지급된 후보는 제외할 수 없다
        getAs(owner, "/api/v1/stores/" + storeId + "/attendance-closings/2030-01")
                .andExpect(jsonPath("$.cancelable").value(false))
                .andExpect(jsonPath("$.rewards.approved").value(2));
        postAs(owner, "/api/v1/stores/" + storeId + "/attendance-closings/2030-01/cancel")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("K006"));
        Long approved = ((Number) JsonPath.read(rewards, "$.groups[0].candidates[0].candidateId")).longValue();
        postAs(owner, candidateUrl(approved) + "/exclude")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("R003"));
    }

    @Test
    void cancellingVoidsCandidatesAndReclosingRecalculates() throws Exception {
        januaryWork();
        now("2030-02-01T07:00:00");
        close("2030-01").andExpect(jsonPath("$.rewards.pending").value(4));

        postAs(owner, "/api/v1/stores/" + storeId + "/attendance-closings/2030-01/cancel").andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT status FROM reward_candidates", String.class))
                .containsExactly("VOIDED");
        getAs(owner, rewardsUrl("2030-01")).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("K005"));

        // 규칙을 끈 뒤 재마감하면 켜진 규칙만 다시 계산 (이전 후보는 VOIDED로 남는다)
        postAs(owner, rulesUrl() + "/" + hoursRuleId + "/deactivate").andExpect(jsonPath("$.active").value(false));
        close("2030-01")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rewards.pending").value(1));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM reward_candidates", Integer.class)).isEqualTo(5);
    }

    @Test
    void ruleWithDeactivatedCouponIsSkippedWithWarning() throws Exception {
        januaryWork();
        postAs(owner, "/api/v1/stores/" + storeId + "/coupon-templates/" + templateId + "/deactivate")
                .andExpect(status().isOk());

        now("2030-02-01T07:00:00");
        close("2030-01").andExpect(jsonPath("$.rewards.pending").value(0));
        getAs(owner, rewardsUrl("2030-01"))
                .andExpect(jsonPath("$.groups.length()").value(0))
                .andExpect(jsonPath("$.skippedRules.length()").value(2))
                .andExpect(jsonPath("$.skippedRules[0].couponName").value("음료 1잔 무료"));
        getAs(manager, rulesUrl()).andExpect(jsonPath("$[0].couponActive").value(false));
        // 중지된 쿠폰 종류로는 규칙을 만들 수 없다
        createRule("WORK_HOURS", "누적 근무 보상", "\"minWorkHours\":8", 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P002"));
    }

    @Test
    void onlyOwnerManagesRulesAndApproves() throws Exception {
        getAs(manager, rulesUrl()).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        getAs(a, rulesUrl()).andExpect(status().isForbidden());
        postAs(manager, rulesUrl(), ruleJson("PERFECT_ATTENDANCE", "개근 보상", "\"minScheduleCount\":12", 1))
                .andExpect(status().isForbidden());
        postAs(manager, rulesUrl() + "/" + perfectRuleId + "/deactivate").andExpect(status().isForbidden());

        now("2030-02-01T07:00:00");
        close("2030-01").andExpect(status().isCreated());
        postAs(manager, rewardsUrl("2030-01") + "/approve").andExpect(status().isForbidden());

        // 조건 검증: 유형에 맞는 값, 범위, 다른 매장 쿠폰 종류
        createRule("PERFECT_ATTENDANCE", "개근 보상", "\"minWorkHours\":8", 1)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("R004"));
        createRule("PERFECT_ATTENDANCE", "개근 보상", "\"minScheduleCount\":101", 1).andExpect(status().isBadRequest());
        createRule("PERFECT_ATTENDANCE", "분할 근무 개근", "\"minScheduleCount\":100", 1).andExpect(status().isCreated());
        createRule("WORK_HOURS", "누적 근무 보상", "\"minWorkHours\":8", 11).andExpect(status().isBadRequest());
        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);
        postAs(otherOwner, "/api/v1/stores/" + otherStore + "/reward-rules",
                ruleJson("WORK_HOURS", "누적 근무 보상", "\"minWorkHours\":8", 1))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("P001"));
        postAs(otherOwner, "/api/v1/stores/" + otherStore + "/reward-rules/" + perfectRuleId + "/deactivate")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("R001"));

        // 수정은 다음 마감부터: 같은 유형 안에서 조건·이름·장수를 바꿀 수 있다
        putAs(owner, rulesUrl() + "/" + perfectRuleId, ruleJson("PERFECT_ATTENDANCE", "주 3일 개근", "\"minScheduleCount\":12", 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("PERFECT_ATTENDANCE"))
                .andExpect(jsonPath("$.name").value("주 3일 개근"))
                .andExpect(jsonPath("$.minScheduleCount").value(12))
                .andExpect(jsonPath("$.minWorkHours").value(nullValue()))
                .andExpect(jsonPath("$.quantity").value(3));
    }

    @Test
    void ruleTypeCannotBeChanged() throws Exception {
        putAs(owner, rulesUrl() + "/" + hoursRuleId, ruleJson("PERFECT_ATTENDANCE", "주 3일 개근", "\"minScheduleCount\":12", 3))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("R005"));
        putAs(owner, rulesUrl() + "/" + perfectRuleId, ruleJson("WORK_HOURS", "누적 근무 보상", "\"minWorkHours\":8", 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("R005"));

        // 거절된 수정은 아무것도 바꾸지 않는다
        getAs(owner, rulesUrl())
                .andExpect(jsonPath("$[?(@.ruleId == " + hoursRuleId + ")].type").value("WORK_HOURS"))
                .andExpect(jsonPath("$[?(@.ruleId == " + hoursRuleId + ")].minWorkHours").value(8))
                .andExpect(jsonPath("$[?(@.ruleId == " + perfectRuleId + ")].type").value("PERFECT_ATTENDANCE"))
                .andExpect(jsonPath("$[?(@.ruleId == " + perfectRuleId + ")].minScheduleCount").value(2));
    }

    @Test
    void progressShowsThisMonthInRealTime() throws Exception {
        // 1/15 기준: a는 개근 유지 중(남은 일정 1), b는 1/8 지각, 매니저는 일정이 2회 미만
        januaryWork();
        createSchedule(owner, storeId, aMemberId, "2030-01-20T09:00:00", "2030-01-20T18:00:00", 60);
        now("2030-01-15T12:00:00");

        getAs(a, progressUrl())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("PERFECT_ATTENDANCE"))
                .andExpect(jsonPath("$[0].status").value("ON_TRACK"))
                .andExpect(jsonPath("$[0].remainingSchedules").value(1))
                .andExpect(jsonPath("$[0].couponName").value("음료 1잔 무료"))
                .andExpect(jsonPath("$[0].quantity").value(1))
                .andExpect(jsonPath("$[1].status").value("ACHIEVED"))
                .andExpect(jsonPath("$[1].workMinutes").value(970))
                .andExpect(jsonPath("$[1].quantity").value(2));
        getAs(b, progressUrl())
                .andExpect(jsonPath("$[0].status").value("MISSED"))
                .andExpect(jsonPath("$[0].failureDate").value("2030-01-08"))
                .andExpect(jsonPath("$[0].failureKind").value("LATE"));
        getAs(manager, progressUrl())
                .andExpect(jsonPath("$[0].status").value("NOT_ELIGIBLE"))
                .andExpect(jsonPath("$[0].scheduleCount").value(1))
                .andExpect(jsonPath("$[1].status").value("ACHIEVED"));
        getAs(owner, progressUrl()).andExpect(jsonPath("$.length()").value(0));

        // 누적 근무 미달이면 남은 시간
        putAs(owner, rulesUrl() + "/" + hoursRuleId, ruleJson("WORK_HOURS", "누적 근무 보상", "\"minWorkHours\":20", 2))
                .andExpect(status().isOk());
        getAs(a, progressUrl())
                .andExpect(jsonPath("$[1].status").value("ON_TRACK"))
                .andExpect(jsonPath("$[1].remainingMinutes").value(20 * 60 - 970));
    }

    private ResultActions close(String month) throws Exception {
        return postAs(owner, "/api/v1/stores/" + storeId + "/attendance-closings", "{\"yearMonth\":\"" + month + "\"}");
    }

    private ResultActions createRule(String type, String name, String condition, int quantity) throws Exception {
        return postAs(owner, rulesUrl(), ruleJson(type, name, condition, quantity));
    }

    private String ruleJson(String type, String name, String condition, int quantity) {
        return "{\"type\":\"" + type + "\",\"name\":\"" + name + "\"," + condition
                + ",\"couponTemplateId\":" + templateId + ",\"quantity\":" + quantity + "}";
    }

    private static Long id(ResultActions result, String path) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    private String rulesUrl() {
        return "/api/v1/stores/" + storeId + "/reward-rules";
    }

    private String rewardsUrl(String month) {
        return "/api/v1/stores/" + storeId + "/attendance-closings/" + month + "/rewards";
    }

    private String candidateUrl(Long candidateId) {
        return "/api/v1/stores/" + storeId + "/reward-candidates/" + candidateId;
    }

    private String progressUrl() {
        return "/api/v1/stores/" + storeId + "/rewards/me/progress";
    }
}
