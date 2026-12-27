package com.seungwon.hrreward.payroll.controller;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 월 마감 → 임금명세서. 2026년 12월, 직원 근무 3건 (2026-12-14는 월요일, 시급 10,320원, 5인 이상, 3.3%):
 * - 12/14 09:00~13:00 퇴근 완료 240분
 * - 12/15 09:00~13:00 출근 후 퇴근 누락 → 일정 종료까지 추정 240분
 * - 12/16 18:00~24:00 퇴근 완료 360분, 22~24시 야간 120분
 * 기본급 840분 × 10,320 ÷ 60 = 144,480 / 야간 120분 × 10,320 × 0.5 ÷ 60 = 10,320 / 지급 총액 154,800
 * 소득세 154,800 × 3% = 4,644 → 4,640, 지방소득세 464 → 460, 공제 5,100, 실지급 149,700.
 * 그 주 소정 14시간이라 주휴 없음. 지급일: 다음 달 10일 = 2027-01-10
 */
class PayStatementControllerTest extends AttendanceApiTestSupport {

    private Long owner;
    private Long storeId;
    private Long employee;
    private Long memberId;
    private Long manager;

    @BeforeEach
    void setUp() throws Exception {
        owner = createUser();
        storeId = createStore(owner);
        employee = createUser();
        memberId = addActiveEmployee(storeId, owner, employee);
        manager = createUser();
        addActiveManager(storeId, owner, manager);

        now("2026-12-01T00:00:00");
        createSchedule(owner, storeId, memberId, "2026-12-14T09:00:00", "2026-12-14T13:00:00");
        createSchedule(owner, storeId, memberId, "2026-12-15T09:00:00", "2026-12-15T13:00:00");
        createSchedule(owner, storeId, memberId, "2026-12-16T18:00:00", "2026-12-17T00:00:00");
        now("2026-12-14T09:00:00");
        clockInOk(employee, storeId);
        now("2026-12-14T13:00:00");
        clockOut(employee, storeId).andExpect(status().isOk());
        now("2026-12-15T09:00:00");
        clockInOk(employee, storeId);
        // 12/15 퇴근을 누르지 않고 12/16에 출근 → 12/15는 퇴근 누락
        now("2026-12-16T18:00:00");
        clockInOk(employee, storeId);
        now("2026-12-17T00:00:00");
        clockOut(employee, storeId).andExpect(status().isOk());
        now("2027-01-05T10:00:00");
    }

    @Test
    void closingIssuesStatementWithLegalItems() throws Exception {
        usePayroll(true);
        putAs(owner, store() + "/members/" + memberId + "/pay-profile", "{\"deductionType\":\"BUSINESS_INCOME\"}")
                .andExpect(status().isOk());

        // 마감 전: 퇴근 누락은 경고만 (마감 가능)
        closingMonth(owner)
                .andExpect(jsonPath("$.closable").value(true))
                .andExpect(jsonPath("$.payrollWarnings.length()").value(1))
                .andExpect(jsonPath("$.payrollWarnings[0].code").value("MISSING_CLOCK_OUT_ESTIMATED"))
                .andExpect(jsonPath("$.payrollWarnings[0].memberId").value(memberId))
                .andExpect(jsonPath("$.payrollWarnings[0].count").value(1))
                .andExpect(jsonPath("$.payrollWarnings[0].blocking").value(false));
        close().andExpect(status().isCreated());

        // 근무가 없는 사장님·매니저는 명세서가 없다
        getAs(owner, statementsUrl() + "?month=2026-12")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].memberId").value(memberId))
                .andExpect(jsonPath("$[0].netPay").value(149700))
                .andExpect(jsonPath("$[0].cancelled").value(false));

        Long statementId = statementIdOf(getAs(employee, statementsUrl() + "/me?month=2026-12"));
        String body = getAs(owner, statementsUrl() + "/" + statementId)
                .andExpect(status().isOk())
                // ① 성명·사원번호 ② 지급일 ③ 임금 총액
                .andExpect(jsonPath("$.memberName").isNotEmpty())
                .andExpect(jsonPath("$.employeeNumber").value(memberId))
                .andExpect(jsonPath("$.periodStart").value("2026-12-01"))
                .andExpect(jsonPath("$.periodEnd").value("2026-12-31"))
                .andExpect(jsonPath("$.payDate").value("2027-01-10"))
                .andExpect(jsonPath("$.grossPay").value(154800))
                // ④ 항목별 금액
                .andExpect(jsonPath("$.payItems.basePay").value(144480))
                .andExpect(jsonPath("$.payItems.nightPay").value(10320))
                .andExpect(jsonPath("$.payItems.weeklyHolidayPay").value(0))
                // ⑤ 근로시간 수와 연장·야간·휴일 시간 수
                .andExpect(jsonPath("$.hours.workMinutes").value(840))
                .andExpect(jsonPath("$.hours.nightMinutes").value(120))
                .andExpect(jsonPath("$.hours.overtimeMinutes").value(0))
                .andExpect(jsonPath("$.hours.holidayMinutes").value(0))
                // ⑥ 공제 항목별 금액, 실지급액
                .andExpect(jsonPath("$.deductions.incomeTax").value(4640))
                .andExpect(jsonPath("$.deductions.localIncomeTax").value(460))
                .andExpect(jsonPath("$.totalDeduction").value(5100))
                .andExpect(jsonPath("$.netPay").value(149700))
                // 추정(퇴근 누락)·반영 안 된 항목
                .andExpect(jsonPath("$.estimated").value(true))
                .andExpect(jsonPath("$.hours.estimatedMinutes").value(240))
                .andExpect(jsonPath("$.excludedItems").value(hasItem("PUBLIC_HOLIDAY_PAID_LEAVE")))
                .andExpect(jsonPath("$.workforceSize").value("FIVE_OR_MORE"))
                .andExpect(jsonPath("$.deductionType").value("BUSINESS_INCOME"))
                .andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> lines = JsonPath.read(body, "$.lines");
        // 계산 방법 줄: 지급 줄은 시간 수·시급·배율이 있고 메모에 시간이 적혀 있다
        assertThat(lines).filteredOn(l -> l.get("item").equals("BASE"))
                .singleElement().satisfies(l -> {
                    assertThat(new BigDecimal(l.get("minutes").toString())).isEqualByComparingTo("840");
                    assertThat(new BigDecimal(l.get("hourlyWage").toString())).isEqualByComparingTo("10320");
                    assertThat((String) l.get("note")).contains("14시간");
                });
        assertThat(lines).filteredOn(l -> l.get("item").equals("NIGHT"))
                .singleElement().satisfies(l -> {
                    assertThat(new BigDecimal(l.get("minutes").toString())).isEqualByComparingTo("120");
                    assertThat(new BigDecimal(l.get("multiplier").toString())).isEqualByComparingTo("0.5");
                    assertThat((String) l.get("note")).contains("2시간");
                });
        // 줄 금액 합 = 항목 금액
        assertThat(sum(lines, "BASE")).isEqualByComparingTo("144480");
        assertThat(sum(lines, "NIGHT")).isEqualByComparingTo("10320");
        assertThat(sum(lines, "INCOME_TAX")).isEqualByComparingTo("4640");
        assertThat(sum(lines, "LOCAL_INCOME_TAX")).isEqualByComparingTo("460");
        assertThat(sum(lines, "BASE", "WEEKLY_HOLIDAY", "OVERTIME", "NIGHT", "HOLIDAY", "HOLIDAY_OVER8"))
                .isEqualByComparingTo("154800");
    }

    @Test
    void employeeSeesStatementEvenWhenPreviewIsHidden() throws Exception {
        usePayroll(false);
        close().andExpect(status().isCreated());

        // 예상 급여는 숨김, 확정 명세서는 법정 교부 대상이라 보인다
        getAs(employee, store() + "/payroll/me?month=2026-12")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("Y004"));
        Long statementId = statementIdOf(getAs(employee, statementsUrl() + "/me?month=2026-12")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPay").value(154800)));
        getAs(employee, statementsUrl() + "/" + statementId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeNumber").value(memberId));
    }

    @Test
    void managerCannotSeeOthersStatements() throws Exception {
        usePayroll(true);
        close().andExpect(status().isCreated());
        Long statementId = statementIdOf(getAs(employee, statementsUrl() + "/me?month=2026-12"));

        getAs(manager, statementsUrl() + "?month=2026-12")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("C005"));
        getAs(manager, statementsUrl() + "/" + statementId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("Y005"));
        getAs(manager, statementsUrl() + "/me?month=2026-12")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("Y005"));
        // 직원도 목록은 못 보고, 다른 매장 사람은 상세도 못 본다
        getAs(employee, statementsUrl() + "?month=2026-12").andExpect(status().isForbidden());
        Long outsider = createUser();
        createStore(outsider);
        getAs(outsider, statementsUrl() + "/" + statementId).andExpect(status().isForbidden());
        // 마감 미리보기는 매니저도 보지만 급여 경고는 사장님에게만
        postAs(owner, closingsUrl() + "/2026-12/cancel").andExpect(status().isOk());
        closingMonth(manager).andExpect(jsonPath("$.payrollWarnings.length()").value(0));
        closingMonth(owner).andExpect(jsonPath("$.payrollWarnings.length()").value(1));
    }

    @Test
    void cancelHidesStatementFromEmployeeAndReclosingIssuesNewOne() throws Exception {
        usePayroll(true);
        close().andExpect(status().isCreated());
        Long first = statementIdOf(getAs(employee, statementsUrl() + "/me?month=2026-12"));

        postAs(owner, closingsUrl() + "/2026-12/cancel").andExpect(status().isOk());
        getAs(employee, statementsUrl() + "/me?month=2026-12")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("Y005"));
        getAs(employee, statementsUrl() + "/" + first).andExpect(status().isNotFound());
        // 사장님에게는 취소됨으로 남는다
        getAs(owner, statementsUrl() + "?month=2026-12")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].cancelled").value(true));
        getAs(owner, statementsUrl() + "/" + first).andExpect(jsonPath("$.cancelled").value(true));

        close().andExpect(status().isCreated());
        Long second = statementIdOf(getAs(employee, statementsUrl() + "/me?month=2026-12"));
        assertThat(second).isNotEqualTo(first);
        getAs(owner, statementsUrl() + "?month=2026-12")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].statementId").value(second))
                .andExpect(jsonPath("$[0].cancelled").value(false))
                .andExpect(jsonPath("$[1].statementId").value(first))
                .andExpect(jsonPath("$[1].cancelled").value(true));
    }

    @Test
    void formerEmployeeCanReadOnlyOwnStatements() throws Exception {
        // 다른 직원도 12/18에 일해 명세서가 생긴다
        Long other = createUser();
        Long otherMember = addActiveEmployee(storeId, owner, other);
        now("2026-12-17T00:00:00");
        createSchedule(owner, storeId, otherMember, "2026-12-18T09:00:00", "2026-12-18T13:00:00");
        now("2026-12-18T09:00:00");
        clockInOk(other, storeId);
        now("2026-12-18T13:00:00");
        clockOut(other, storeId).andExpect(status().isOk());
        now("2027-01-05T10:00:00");
        usePayroll(true);
        close().andExpect(status().isCreated());
        Long otherStatement = statementIdOf(getAs(other, statementsUrl() + "/me?month=2026-12"));

        postAs(employee, store() + "/leave").andExpect(status().isNoContent());

        // 퇴사해도 본인 확정 명세서 목록·상세는 볼 수 있다
        String list = getAs(employee, statementsUrl() + "/mine")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].memberId").value(memberId))
                .andReturn().getResponse().getContentAsString();
        Long own = ((Number) JsonPath.read(list, "$[0].statementId")).longValue();
        getAs(employee, statementsUrl() + "/" + own)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netPay").value(154800));
        getAs(employee, "/api/v1/me/former-stores")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].storeId").value(storeId))
                .andExpect(jsonPath("$[0].type").value("STORE"))
                .andExpect(jsonPath("$[0].statementCount").value(1));

        // 다른 직원 명세서는 없는 것으로, 그 밖의 매장 API는 지금처럼 403
        getAs(employee, statementsUrl() + "/" + otherStatement)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("Y005"));
        getAs(employee, statementsUrl() + "/me?month=2026-12").andExpect(status().isForbidden());
        getAs(employee, statementsUrl() + "?month=2026-12").andExpect(status().isForbidden());
        getAs(employee, store() + "/payroll/me?month=2026-12").andExpect(status().isForbidden());
        getAs(employee, store() + "/schedules?from=2026-12-01&to=2026-12-31").andExpect(status().isForbidden());
        postAs(employee, store() + "/attendances/clock-in").andExpect(status().isForbidden());

        // 지금 직원은 퇴사 매장 목록이 비어 있고, 소속이 없던 사람은 명세서 목록도 403
        getAs(other, "/api/v1/me/former-stores").andExpect(jsonPath("$.length()").value(0));
        Long outsider = createUser();
        getAs(outsider, statementsUrl() + "/mine").andExpect(status().isForbidden());
    }

    @Test
    void workforceSizeNotChosenBlocksClosing() throws Exception {
        setStoreWage("2026-01-01");

        closingMonth(owner)
                .andExpect(jsonPath("$.closable").value(false))
                .andExpect(jsonPath("$.payrollWarnings[0].code").value("WORKFORCE_SIZE_NOT_SET"))
                .andExpect(jsonPath("$.payrollWarnings[0].blocking").value(true));
        closingMonth(manager).andExpect(jsonPath("$.closable").value(false));
        close().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("Y006"));
        closingMonth(owner).andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void storeWithoutWagesClosesWithoutStatements() throws Exception {
        closingMonth(owner)
                .andExpect(jsonPath("$.closable").value(true))
                .andExpect(jsonPath("$.payrollWarnings.length()").value(0));
        close().andExpect(status().isCreated());

        getAs(owner, statementsUrl() + "?month=2026-12").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void memberWithoutWageIsWarnedAndSkipped() throws Exception {
        // 12/16부터 시급 → 12/14·12/15 근무에 시급이 없다
        setStoreWage("2026-12-16");
        putAs(owner, store() + "/pay-settings", settingsJson(true)).andExpect(status().isOk());

        closingMonth(owner)
                .andExpect(jsonPath("$.closable").value(true))
                .andExpect(jsonPath("$.payrollWarnings[*].code").value(hasItem("WAGE_NOT_SET")));
        close().andExpect(status().isCreated());

        getAs(owner, statementsUrl() + "?month=2026-12").andExpect(jsonPath("$.length()").value(0));
        getAs(employee, statementsUrl() + "/me?month=2026-12").andExpect(status().isNotFound());
    }

    @Test
    void belowMinimumWageIsWarnedButIssued() throws Exception {
        postAs(owner, store() + "/hourly-wages", "{\"hourlyWage\":10000,\"effectiveFrom\":\"2026-01-01\"}")
                .andExpect(status().isCreated());
        putAs(owner, store() + "/pay-settings", settingsJson(true)).andExpect(status().isOk());

        closingMonth(owner).andExpect(jsonPath("$.payrollWarnings[*].code").value(hasItem("BELOW_MINIMUM_WAGE")));
        close().andExpect(status().isCreated());

        getAs(employee, statementsUrl() + "/me?month=2026-12")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines[0].note").value(containsString("10,000")));
    }

    private void usePayroll(boolean visibleToEmployees) throws Exception {
        setStoreWage("2026-01-01");
        putAs(owner, store() + "/pay-settings", settingsJson(visibleToEmployees)).andExpect(status().isOk());
    }

    private void setStoreWage(String effectiveFrom) throws Exception {
        postAs(owner, store() + "/hourly-wages", "{\"hourlyWage\":10320,\"effectiveFrom\":\"" + effectiveFrom + "\"}")
                .andExpect(status().isCreated());
    }

    private static String settingsJson(boolean visibleToEmployees) {
        return "{\"workforceSize\":\"FIVE_OR_MORE\",\"payrollVisibleToEmployees\":" + visibleToEmployees
                + ",\"payDay\":10,\"payMonthOffset\":1}";
    }

    private ResultActions close() throws Exception {
        return postAs(owner, closingsUrl(), "{\"yearMonth\":\"2026-12\"}");
    }

    private ResultActions closingMonth(Long userId) throws Exception {
        return getAs(userId, closingsUrl() + "/2026-12");
    }

    private static Long statementIdOf(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.statementId")).longValue();
    }

    private static BigDecimal sum(List<Map<String, Object>> lines, String... items) {
        List<String> wanted = List.of(items);
        return lines.stream()
                .filter(l -> wanted.contains((String) l.get("item")))
                .map(l -> new BigDecimal(l.get("amount").toString()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String store() {
        return "/api/v1/stores/" + storeId;
    }

    private String statementsUrl() {
        return store() + "/payroll/statements";
    }

    private String closingsUrl() {
        return store() + "/attendance-closings";
    }
}
