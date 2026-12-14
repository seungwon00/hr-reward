package com.seungwon.hrreward.payroll.controller;

import com.seungwon.hrreward.attendance.AttendanceApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 이번 달 예상 급여 미리보기와 급여 권한. 2026-12-14는 월요일.
 * 직원이 12/14 09:00~13:00(휴게 없음) 일한다 → 240분 × 10,320원 = 41,280원 (그 주 소정 4시간이라 주휴 없음)
 */
class PayrollControllerTest extends AttendanceApiTestSupport {

    private static final String MONTH = "2026-12";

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
        now("2026-12-14T09:00:00");
        clockInOk(employee, storeId);
        now("2026-12-14T13:00:00");
        clockOut(employee, storeId).andExpect(status().isOk());
        now("2026-12-14T14:00:00");
    }

    @Test
    void ownerSeesEveryoneWithWorkAndTotals() throws Exception {
        // 시급이 없으면 금액 없이 경고, 합계에서 빠진다
        month(owner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows.length()").value(1))
                .andExpect(jsonPath("$.rows[0].memberId").value(memberId))
                .andExpect(jsonPath("$.rows[0].workMinutes").value(240))
                .andExpect(jsonPath("$.rows[0].amounts").value(nullValue()))
                .andExpect(jsonPath("$.totals.grossPay").value(0))
                .andExpect(jsonPath("$.totals.membersWithoutWage").value(1));

        setStoreWage("10320");
        month(owner)
                .andExpect(jsonPath("$.month").value(MONTH))
                .andExpect(jsonPath("$.rows[0].amounts.basePay").value(41280))
                .andExpect(jsonPath("$.rows[0].amounts.weeklyHolidayPay").value(0))
                .andExpect(jsonPath("$.rows[0].amounts.grossPay").value(41280))
                .andExpect(jsonPath("$.rows[0].amounts.netPay").value(41280))
                .andExpect(jsonPath("$.totals.grossPay").value(41280))
                .andExpect(jsonPath("$.totals.membersWithoutWage").value(0));

        // 3.3%: 소득세 41,280 × 3% = 1,238.4 → 1,230, 지방소득세 123 → 120
        putAs(owner, "/api/v1/stores/" + storeId + "/members/" + memberId + "/pay-profile",
                "{\"deductionType\":\"BUSINESS_INCOME\"}").andExpect(status().isOk());
        month(owner)
                .andExpect(jsonPath("$.rows[0].deductionType").value("BUSINESS_INCOME"))
                .andExpect(jsonPath("$.rows[0].amounts.incomeTax").value(1230))
                .andExpect(jsonPath("$.rows[0].amounts.localIncomeTax").value(120))
                .andExpect(jsonPath("$.rows[0].amounts.netPay").value(39930))
                .andExpect(jsonPath("$.totals.netPay").value(39930));
    }

    @Test
    void employeeSeesOnlyOwnRow() throws Exception {
        setStoreWage("10320");

        mine(employee)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(memberId))
                .andExpect(jsonPath("$.amounts.grossPay").value(41280));
        // 근무가 없는 구성원도 빈 행을 받는다
        mine(manager)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workMinutes").value(0));
    }

    @Test
    void employeeGetsForbiddenWhenStoreHidesPayroll() throws Exception {
        putAs(owner, "/api/v1/stores/" + storeId + "/pay-settings",
                "{\"workforceSize\":\"UNDER_FIVE\",\"payrollVisibleToEmployees\":false,\"payDay\":10,\"payMonthOffset\":1}").andExpect(status().isOk());

        mine(employee)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("Y004"));
        mine(manager).andExpect(status().isForbidden());
        month(owner).andExpect(status().isOk());
    }

    @Test
    void managerCannotSeeWagesOrLaborCost() throws Exception {
        String store = "/api/v1/stores/" + storeId;

        forbidden(month(manager));
        forbidden(getAs(manager, store + "/hourly-wages"));
        forbidden(getAs(manager, store + "/hourly-wages?memberId=" + memberId));
        forbidden(postAs(manager, store + "/hourly-wages", "{\"hourlyWage\":10320,\"effectiveFrom\":\"2026-01-01\"}"));
        forbidden(getAs(manager, store + "/pay-settings"));
        forbidden(putAs(manager, store + "/pay-settings",
                "{\"workforceSize\":\"UNDER_FIVE\",\"payrollVisibleToEmployees\":true,\"payDay\":10,\"payMonthOffset\":1}"));
        forbidden(getAs(manager, store + "/members/" + memberId + "/pay-profile"));
        forbidden(putAs(manager, store + "/members/" + memberId + "/pay-profile", "{\"deductionType\":\"NONE\"}"));
    }

    @Test
    void employeeAndOutsiderCannotSeeLaborCost() throws Exception {
        Long outsider = createUser();
        createStore(outsider);

        forbidden(month(employee));
        forbidden(getAs(employee, "/api/v1/stores/" + storeId + "/hourly-wages"));
        // 다른 매장 사장님은 이 매장의 표도 본인 급여도 못 본다
        forbidden(month(outsider));
        forbidden(mine(outsider));
    }

    private void setStoreWage(String wage) throws Exception {
        postAs(owner, "/api/v1/stores/" + storeId + "/hourly-wages",
                "{\"hourlyWage\":" + wage + ",\"effectiveFrom\":\"2026-01-01\"}").andExpect(status().isCreated());
    }

    private ResultActions month(Long userId) throws Exception {
        return getAs(userId, "/api/v1/stores/" + storeId + "/payroll?month=" + MONTH);
    }

    private ResultActions mine(Long userId) throws Exception {
        return getAs(userId, "/api/v1/stores/" + storeId + "/payroll/me?month=" + MONTH);
    }

    private static void forbidden(ResultActions result) throws Exception {
        result.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("C005"));
    }
}
