package com.seungwon.hrreward.coupon.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 2030-12-03 15:00에 7일짜리 쿠폰 지급 → 12/9까지 사용 가능, 12/10 00:00 만료
class CouponControllerTest extends AttendanceApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long manager;
    private Long managerMemberId;
    private Long employee;
    private Long employeeMemberId;
    private Long templateId;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        manager = createUser();
        managerMemberId = addActiveManager(storeId, owner, manager);
        employee = createUser();
        employeeMemberId = addActiveEmployee(storeId, owner, employee);
        now("2030-12-03T15:00:00");
        templateId = createTemplate(manager, "음료 1잔 무료", 7);
    }

    @Test
    void issueSnapshotsTemplateAndShowsRemainingDays() throws Exception {
        Long otherEmployee = createUser();
        Long otherMemberId = addActiveEmployee(storeId, owner, otherEmployee);

        String body = issue(manager, templateId, "대타 고마워요", employeeMemberId, otherMemberId)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("음료 1잔 무료"))
                .andExpect(jsonPath("$[0].source").value("MANUAL"))
                .andExpect(jsonPath("$[0].reason").value("대타 고마워요"))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].issuedAt").value("2030-12-03T15:00:00"))
                .andExpect(jsonPath("$[0].expiresAt").value("2030-12-10T00:00:00"))
                .andExpect(jsonPath("$[0].lastValidDate").value("2030-12-09"))
                .andExpect(jsonPath("$[0].daysLeft").value(6))
                .andReturn().getResponse().getContentAsString();
        List<String> codes = JsonPath.read(body, "$[*].code");
        assertThat(codes).hasSize(2).doesNotHaveDuplicates().allMatch(c -> c.matches("[23456789A-HJKMNP-Z]{10}"));

        // 템플릿을 고치고 중지해도 이미 받은 쿠폰은 그대로
        putAs(manager, templatesUrl() + "/" + templateId, "{\"name\":\"식사 1회 제공\",\"validDays\":30}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("식사 1회 제공"));
        postAs(manager, templatesUrl() + "/" + templateId + "/deactivate").andExpect(jsonPath("$.active").value(false));
        getAs(employee, couponsUrl() + "/me")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("음료 1잔 무료"))
                .andExpect(jsonPath("$[0].lastValidDate").value("2030-12-09"));

        issue(manager, templateId, "칭찬", employeeMemberId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P002"));
        getAs(manager, templatesUrl()).andExpect(jsonPath("$.length()").value(0));
        getAs(manager, templatesUrl() + "?includeInactive=true").andExpect(jsonPath("$[0].active").value(false));
        postAs(manager, templatesUrl() + "/" + templateId + "/activate").andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void issuesQuantityPerMemberAsSeparateCoupons() throws Exception {
        Long other = createUser();
        Long otherMemberId = addActiveEmployee(storeId, owner, other);

        String body = postAs(manager, couponsUrl(), issueJson(templateId, "오픈 준비 고마워요", 3, employeeMemberId, otherMemberId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].templateId").value(templateId))
                .andReturn().getResponse().getContentAsString();
        List<String> codes = JsonPath.read(body, "$[*].code");
        List<Integer> memberIds = JsonPath.read(body, "$[*].memberId");
        assertThat(codes).doesNotHaveDuplicates();
        assertThat(memberIds).filteredOn(id -> id.longValue() == employeeMemberId).hasSize(3);

        // 1장 = 1회 사용: 한 장을 써도 나머지 두 장은 그대로
        getAs(employee, couponsUrl() + "/me").andExpect(jsonPath("$.length()").value(3));
        Long oneOfThree = jdbcTemplate.queryForObject(
                "SELECT MIN(id) FROM coupons WHERE store_member_id = ?", Long.class, employeeMemberId);
        postAs(owner, couponsUrl() + "/" + oneOfThree + "/use").andExpect(status().isOk());
        getAs(employee, couponsUrl() + "/me").andExpect(jsonPath("$.length()").value(2));
        getAs(employee, "/api/v1/me/stores").andExpect(jsonPath("$[0].availableCouponCount").value(2));
    }

    @Test
    void quantityAndTotalAreLimited() throws Exception {
        postAs(manager, couponsUrl(), issueJson(templateId, "칭찬", 0, employeeMemberId)).andExpect(status().isBadRequest());
        postAs(manager, couponsUrl(), issueJson(templateId, "칭찬", 11, employeeMemberId)).andExpect(status().isBadRequest());

        // 총 장수(인원 × 1인당 장수)는 100장까지: 10명 × 10장은 되고 11명 × 10장은 거절
        Long[] members = new Long[11];
        for (int i = 0; i < members.length; i++) {
            members[i] = addActiveEmployee(storeId, owner, createUser());
        }
        postAs(manager, couponsUrl(), issueJson(templateId, "칭찬", 10, members))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"));
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM coupons", Integer.class)).isZero();

        postAs(manager, couponsUrl(), issueJson(templateId, "칭찬", 10, Arrays.copyOf(members, 10)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(100));
    }

    @Test
    void recipientsMustBeActiveNonOwnerOthers() throws Exception {
        Long ownerMemberId = memberIdOf(storeId, owner);
        issue(manager, templateId, "칭찬", ownerMemberId).andExpect(jsonPath("$.code").value("P007"));
        issue(manager, templateId, "칭찬", managerMemberId).andExpect(jsonPath("$.code").value("P007"));

        Long leaver = createUser();
        Long leaverId = addActiveEmployee(storeId, owner, leaver);
        postAs(owner, membersUrl(storeId) + "/" + leaverId + "/resign").andExpect(status().isOk());
        issue(manager, templateId, "칭찬", employeeMemberId, leaverId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P007"));

        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);
        Long outsiderMemberId = addActiveEmployee(otherStore, otherOwner, createUser());
        issue(manager, templateId, "칭찬", outsiderMemberId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("M005"));

        // 실패한 요청은 하나도 지급하지 않는다
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM coupons", Integer.class)).isZero();
        // 매니저는 사장님에게서 받을 수 있다
        issue(owner, templateId, "칭찬", managerMemberId).andExpect(status().isCreated());
    }

    @Test
    void lastMinuteIsUsableAndMidnightIsExpired() throws Exception {
        String code = issuedCode(employeeMemberId);
        Long expiring = issuedId(employeeMemberId);

        now("2030-12-09T23:59:00");
        getAs(employee, couponsUrl() + "/me").andExpect(jsonPath("$[0].daysLeft").value(0));
        // 화면 표시 형식(하이픈, 소문자)으로 입력해도 된다
        String typed = (code.substring(0, 5) + "-" + code.substring(5)).toLowerCase();
        postAs(manager, couponsUrl() + "/redeem", "{\"code\":\"" + typed + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("USED"))
                .andExpect(jsonPath("$.usedAt").value("2030-12-09T23:59:00"))
                .andExpect(jsonPath("$.usedByName").isString());

        now("2030-12-10T00:00:00");
        postAs(manager, couponsUrl() + "/" + expiring + "/use")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P005"));
        getAs(employee, couponsUrl() + "/me").andExpect(jsonPath("$.length()").value(0));
        getAs(employee, couponsUrl() + "/me?status=USED").andExpect(jsonPath("$.length()").value(1));
        getAs(employee, couponsUrl() + "/me?status=EXPIRED")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("EXPIRED"))
                .andExpect(jsonPath("$[0].daysLeft").value(nullValue()));
    }

    @Test
    void usedOnlyOnceAndNeverByRecipient() throws Exception {
        issue(owner, templateId, "오픈 준비 고마워요", managerMemberId).andExpect(status().isCreated());
        Long couponId = issuedId(managerMemberId);

        postAs(manager, couponsUrl() + "/" + couponId + "/use")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P008"));
        postAs(owner, couponsUrl() + "/" + couponId + "/use").andExpect(status().isOk());
        postAs(owner, couponsUrl() + "/" + couponId + "/use")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("P004"));
        postAs(owner, couponsUrl() + "/" + couponId + "/cancel", "{\"reason\":\"실수\"}")
                .andExpect(jsonPath("$.code").value("P004"));
    }

    @Test
    void cancelledCouponShowsInExpiredTabWithReason() throws Exception {
        Long couponId = issuedId(employeeMemberId);

        postAs(manager, couponsUrl() + "/" + couponId + "/cancel", "{\"reason\":\"다른 직원에게 잘못 지급\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelReason").value("다른 직원에게 잘못 지급"))
                .andExpect(jsonPath("$.cancelledByName").isString());

        getAs(employee, couponsUrl() + "/me").andExpect(jsonPath("$.length()").value(0));
        getAs(employee, couponsUrl() + "/me?status=EXPIRED")
                .andExpect(jsonPath("$[0].status").value("CANCELLED"))
                .andExpect(jsonPath("$[0].cancelReason").value("다른 직원에게 잘못 지급"));
        postAs(manager, couponsUrl() + "/" + couponId + "/use").andExpect(jsonPath("$.code").value("P006"));
    }

    @Test
    void reasonsAreOptional() throws Exception {
        // 지급 사유: 생략·빈 값 모두 지급되고 null로 저장
        postAs(manager, couponsUrl(), "{\"templateId\":" + templateId + ",\"memberIds\":[" + employeeMemberId + "]}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].reason").value(nullValue()));
        String body = postAs(manager, couponsUrl(), issueJson(templateId, " ", 1, employeeMemberId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].reason").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        Long couponId = ((Number) JsonPath.read(body, "$[0].couponId")).longValue();

        // 취소 사유: 본문 없이도, 빈 사유로도 취소된다. 취소자는 남는다
        postAs(manager, couponsUrl() + "/" + couponId + "/cancel")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelReason").value(nullValue()))
                .andExpect(jsonPath("$.cancelledByName").isString());
        Long other = issuedId(employeeMemberId);
        postAs(manager, couponsUrl() + "/" + other + "/cancel", "{\"reason\":\"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelReason").value(nullValue()));
        getAs(employee, couponsUrl() + "/me?status=EXPIRED")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].cancelReason").value(nullValue()))
                .andExpect(jsonPath("$[0].cancelledByName").isString());
    }

    @Test
    void leavingCancelsAvailableCouponsAutomatically() throws Exception {
        Long available = issuedId(employeeMemberId);
        Long used = issuedId(employeeMemberId);
        postAs(manager, couponsUrl() + "/" + used + "/use").andExpect(status().isOk());

        now("2030-12-05T10:00:00");
        postAs(owner, membersUrl(storeId) + "/" + employeeMemberId + "/resign").andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForMap(
                "SELECT status, cancel_reason, cancelled_by, cancelled_at FROM coupons WHERE id = ?", available))
                .containsEntry("status", "CANCELLED")
                .containsEntry("cancel_reason", "퇴사")
                .containsEntry("cancelled_by", null)
                .extractingByKey("cancelled_at").isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM coupons WHERE id = ?", String.class, used))
                .isEqualTo("USED");
        getAs(owner, couponsUrl() + "?status=CANCELLED")
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].cancelledByName").value(nullValue()));
    }

    @Test
    void searchFiltersByStatusAndMember() throws Exception {
        Long other = createUser();
        Long otherMemberId = addActiveEmployee(storeId, owner, other);
        Long usedId = issuedId(employeeMemberId);
        issuedId(employeeMemberId);
        issuedId(otherMemberId);
        postAs(manager, couponsUrl() + "/" + usedId + "/use").andExpect(status().isOk());

        getAs(manager, couponsUrl())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.items[0].memberId").value(otherMemberId)); // 최신순
        getAs(manager, couponsUrl() + "?status=AVAILABLE").andExpect(jsonPath("$.totalElements").value(2));
        getAs(manager, couponsUrl() + "?status=USED").andExpect(jsonPath("$.items[0].couponId").value(usedId));
        getAs(manager, couponsUrl() + "?memberId=" + employeeMemberId).andExpect(jsonPath("$.totalElements").value(2));
        getAs(manager, couponsUrl() + "?size=2&page=1")
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalPages").value(2));

        now("2030-12-10T00:00:00");
        getAs(manager, couponsUrl() + "?status=EXPIRED").andExpect(jsonPath("$.totalElements").value(2));
        getAs(manager, couponsUrl() + "?status=AVAILABLE").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void couponsAreScopedToStoreAndOwner() throws Exception {
        Long couponId = issuedId(employeeMemberId);
        String code = jdbcTemplate.queryForObject("SELECT code FROM coupons WHERE id = ?", String.class, couponId);
        Long colleague = createUser();
        addActiveEmployee(storeId, owner, colleague);

        // 쿠폰함은 본인 것만
        getAs(employee, couponsUrl() + "/me/" + couponId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
        getAs(colleague, couponsUrl() + "/me/" + couponId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("P003"));
        getAs(colleague, couponsUrl() + "/me").andExpect(jsonPath("$.length()").value(0));

        // 관리 기능은 MANAGER 이상
        postAs(employee, couponsUrl() + "/" + couponId + "/use").andExpect(status().isForbidden());
        getAs(employee, couponsUrl()).andExpect(status().isForbidden());
        postAs(employee, templatesUrl(), "{\"name\":\"음료 1잔 무료\",\"validDays\":7}").andExpect(status().isForbidden());

        // 다른 매장의 관리자: 자기 매장 경로로 이 매장의 쿠폰 id·코드를 쓰면 404
        Long otherOwner = createUser();
        Long otherStore = createStore(otherOwner);
        postAs(otherOwner, "/api/v1/stores/" + otherStore + "/coupons/" + couponId + "/use")
                .andExpect(status().isNotFound());
        postAs(otherOwner, "/api/v1/stores/" + otherStore + "/coupons/redeem", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("P003"));
        putAs(otherOwner, "/api/v1/stores/" + otherStore + "/coupon-templates/" + templateId,
                "{\"name\":\"식사 1회 제공\",\"validDays\":7}")
                .andExpect(jsonPath("$.code").value("P001"));
    }

    @Test
    void storeCardShowsAvailableCouponCount() throws Exception {
        Long first = issuedId(employeeMemberId);
        issuedId(employeeMemberId);
        postAs(manager, couponsUrl() + "/" + first + "/use").andExpect(status().isOk());

        getAs(employee, "/api/v1/me/stores")
                .andExpect(jsonPath("$[0].availableCouponCount").value(1));
        getAs(owner, "/api/v1/me/stores")
                .andExpect(jsonPath("$[0].availableCouponCount").value(0));
    }

    @Test
    void requestsAreValidated() throws Exception {
        postAs(manager, templatesUrl(), "{\"name\":\"\",\"validDays\":7}").andExpect(status().isBadRequest());
        postAs(manager, templatesUrl(), "{\"name\":\"음료 1잔 무료\",\"validDays\":0}").andExpect(status().isBadRequest());
        postAs(manager, templatesUrl(), "{\"name\":\"음료 1잔 무료\",\"validDays\":366}").andExpect(status().isBadRequest());
        postAs(manager, couponsUrl(), "{\"templateId\":" + templateId + ",\"memberIds\":[],\"reason\":\"칭찬\"}")
                .andExpect(status().isBadRequest());
        postAs(manager, couponsUrl(), issueJson(templateId, "x".repeat(101), 1, employeeMemberId))
                .andExpect(status().isBadRequest());
    }

    private Long createTemplate(Long userId, String name, int validDays) throws Exception {
        String body = postAs(userId, templatesUrl(), "{\"name\":\"" + name + "\",\"validDays\":" + validDays + "}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.templateId")).longValue();
    }

    private ResultActions issue(Long userId, Long template, String reason, Long... memberIds) throws Exception {
        String ids = Arrays.stream(memberIds).map(String::valueOf).collect(Collectors.joining(","));
        return postAs(userId, couponsUrl(),
                "{\"templateId\":" + template + ",\"memberIds\":[" + ids + "],\"reason\":\"" + reason + "\"}");
    }

    private static String issueJson(Long template, String reason, int quantity, Long... memberIds) {
        String ids = Arrays.stream(memberIds).map(String::valueOf).collect(Collectors.joining(","));
        return "{\"templateId\":" + template + ",\"memberIds\":[" + ids + "],\"reason\":\"" + reason
                + "\",\"quantity\":" + quantity + "}";
    }

    // 직원에게 1장 지급하고 id 반환 (지급자: 사장님)
    private Long issuedId(Long memberId) throws Exception {
        String body = issue(owner, templateId, "칭찬", memberId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$[0].couponId")).longValue();
    }

    private String issuedCode(Long memberId) throws Exception {
        String body = issue(owner, templateId, "칭찬", memberId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$[0].code");
    }

    private String couponsUrl() {
        return "/api/v1/stores/" + storeId + "/coupons";
    }

    private String templatesUrl() {
        return "/api/v1/stores/" + storeId + "/coupon-templates";
    }
}
