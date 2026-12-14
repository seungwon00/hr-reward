package com.seungwon.hrreward.payroll.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * 한 직원 한 달 계산 결과. 시간은 귀속일이 그 달인 근무만 센다.
 * - holidayMinutes: 휴일근로 중 하루 8시간 이내, holidayOver8Minutes: 8시간 초과
 * - weeklyHolidayMinutes: 주휴 인정 시간 합 (주 소정근로 ÷ 40 × 8시간이라 분 단위로 나누어떨어지지 않을 수 있다)
 * - amounts: 시급이 없는 날의 근무가 있으면 null (경고 WAGE_NOT_SET)
 * - estimated: 퇴근 누락 추정이 금액에 들어갔다
 */
public record PayrollResult(long workMinutes, long estimatedMinutes, long overtimeMinutes, long nightMinutes,
                            long holidayMinutes, long holidayOver8Minutes, BigDecimal weeklyHolidayMinutes,
                            Amounts amounts, List<PayrollLine> lines, Set<PayrollWarning> warnings,
                            List<ExcludedItem> excludedItems) {

    public boolean estimated() {
        return estimatedMinutes > 0;
    }

    /** 원 단위 금액. 가산 수당은 가산분만, holiday는 8시간 이내·초과 합 */
    public record Amounts(BigDecimal base, BigDecimal weeklyHoliday, BigDecimal overtime, BigDecimal night,
                          BigDecimal holiday, BigDecimal gross, Deductions deductions, BigDecimal net) {
    }

    public record Deductions(BigDecimal incomeTax, BigDecimal localIncomeTax, BigDecimal nationalPension,
                             BigDecimal healthInsurance, BigDecimal longTermCare, BigDecimal employmentInsurance) {

        static final Deductions NONE = new Deductions(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        public BigDecimal total() {
            return incomeTax.add(localIncomeTax).add(nationalPension).add(healthInsurance).add(longTermCare)
                    .add(employmentInsurance);
        }
    }
}
