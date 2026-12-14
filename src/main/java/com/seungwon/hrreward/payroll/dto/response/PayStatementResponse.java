package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.DeductionType;
import com.seungwon.hrreward.payroll.domain.ExcludedItem;
import com.seungwon.hrreward.payroll.domain.PayItem;
import com.seungwon.hrreward.payroll.domain.PayrollStatement;
import com.seungwon.hrreward.payroll.domain.PayrollStatementLine;
import com.seungwon.hrreward.payroll.domain.WorkforceSize;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 임금명세서 (근로기준법 제48조 제2항, 시행령 제27조의2 기재사항).
 * ① 성명 memberName·사원번호 employeeNumber ② 지급일 payDate ③ 임금 총액 grossPay
 * ④ 항목별 금액 payItems ⑤ 계산 방법 lines (시간 수·시급·배율, 연장·야간·휴일 시간 수는 hours에도)
 * ⑥ 공제 항목별 금액 deductions·totalDeduction, 실지급액 netPay.
 * estimated: 퇴근 누락을 일정대로 추정한 시간이 들어 있다, excludedItems: 반영 안 된 항목
 */
public record PayStatementResponse(Long statementId, String storeName, Long employeeNumber, String memberName,
                                   LocalDate periodStart, LocalDate periodEnd, LocalDate payDate,
                                   LocalDateTime issuedAt, boolean cancelled, WorkforceSize workforceSize,
                                   DeductionType deductionType, Hours hours, PayItems payItems, BigDecimal grossPay,
                                   Deductions deductions, BigDecimal totalDeduction, BigDecimal netPay,
                                   boolean estimated, boolean insuranceRatesProvisional,
                                   List<ExcludedItem> excludedItems, List<Line> lines) {

    /** 분 단위. 주휴는 인정 시간(소수 분 가능) */
    public record Hours(int workMinutes, int estimatedMinutes, int overtimeMinutes, int nightMinutes,
                        int holidayMinutes, int holidayOver8Minutes, BigDecimal weeklyHolidayMinutes) {
    }

    /** 연장·야간·휴일은 가산분만 (holiday는 8시간 이내·초과 합) */
    public record PayItems(BigDecimal basePay, BigDecimal weeklyHolidayPay, BigDecimal overtimePay,
                           BigDecimal nightPay, BigDecimal holidayPay) {
    }

    public record Deductions(BigDecimal incomeTax, BigDecimal localIncomeTax, BigDecimal nationalPension,
                             BigDecimal healthInsurance, BigDecimal longTermCare, BigDecimal employmentInsurance) {
    }

    /** 계산 방법 한 줄. 지급은 minutes·hourlyWage·multiplier, 공제는 base·rate */
    public record Line(PayItem item, BigDecimal minutes, BigDecimal hourlyWage, BigDecimal multiplier,
                       BigDecimal base, BigDecimal rate, BigDecimal amount, String note) {

        static Line from(PayrollStatementLine l) {
            return new Line(l.getItem(), l.getMinutes(), l.getHourlyWage(), l.getMultiplier(), l.getBaseAmount(),
                    l.getRate(), l.getAmount(), l.getNote());
        }
    }

    public static PayStatementResponse from(PayrollStatement s) {
        return new PayStatementResponse(s.getId(), s.getStore().getName(), s.getMember().getId(), s.getMemberName(),
                s.getPeriodStart(), s.getPeriodEnd(), s.getPayDate(), s.getIssuedAt(), s.isCancelled(),
                s.getWorkforceSize(), s.getDeductionType(),
                new Hours(s.getWorkMinutes(), s.getEstimatedMinutes(), s.getOvertimeMinutes(), s.getNightMinutes(),
                        s.getHolidayMinutes(), s.getHolidayOver8Minutes(), s.getWeeklyHolidayMinutes()),
                new PayItems(s.getBasePay(), s.getWeeklyHolidayPay(), s.getOvertimePay(), s.getNightPay(),
                        s.getHolidayPay()),
                s.getGrossPay(),
                new Deductions(s.getIncomeTax(), s.getLocalIncomeTax(), s.getNationalPension(),
                        s.getHealthInsurance(), s.getLongTermCare(), s.getEmploymentInsurance()),
                s.getTotalDeduction(), s.getNetPay(), s.isEstimated(), s.isInsuranceRatesProvisional(),
                s.excludedItemList(), s.getLines().stream().map(Line::from).toList());
    }
}
