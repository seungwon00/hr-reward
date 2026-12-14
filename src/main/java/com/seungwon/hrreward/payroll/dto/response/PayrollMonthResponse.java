package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.WorkforceSize;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * 사장님 인건비 표 (이번 달 미리보기, 근태 기록 기준 예상).
 * totals는 금액이 계산된 직원만 더한다 (시급이 없는 직원 수는 membersWithoutWage).
 * 이번 달 총 인건비 = grossPay 합 (사업주 부담 보험료 제외)
 */
public record PayrollMonthResponse(YearMonth month, WorkforceSize workforceSize, boolean insuranceRatesProvisional,
                                   Totals totals, List<PayrollRowResponse> rows) {

    public record Totals(BigDecimal grossPay, BigDecimal totalDeduction, BigDecimal netPay, int membersWithoutWage) {

        public static Totals of(List<PayrollRowResponse> rows) {
            BigDecimal gross = BigDecimal.ZERO;
            BigDecimal deduction = BigDecimal.ZERO;
            BigDecimal net = BigDecimal.ZERO;
            int withoutWage = 0;
            for (PayrollRowResponse row : rows) {
                if (row.amounts() == null) {
                    withoutWage++;
                    continue;
                }
                gross = gross.add(row.amounts().grossPay());
                deduction = deduction.add(row.amounts().totalDeduction());
                net = net.add(row.amounts().netPay());
            }
            return new Totals(gross, deduction, net, withoutWage);
        }
    }
}
