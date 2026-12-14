package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.DeductionType;
import com.seungwon.hrreward.payroll.domain.ExcludedItem;
import com.seungwon.hrreward.payroll.domain.PayItem;
import com.seungwon.hrreward.payroll.domain.PayrollLine;
import com.seungwon.hrreward.payroll.domain.PayrollResult;
import com.seungwon.hrreward.payroll.domain.PayrollWarning;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;

import java.math.BigDecimal;
import java.util.List;

/**
 * 직원 한 명의 이번 달 예상 급여 (근태 기록 기준, 저장하지 않는 미리보기).
 * amounts는 시급이 없는 날의 근무가 있으면 null (warnings에 WAGE_NOT_SET).
 * estimated: 퇴근 누락을 일정 종료까지 추정한 금액이 들어 있다.
 * excludedItems: 법상 생길 수 있지만 반영하지 않은 항목 ("반영 안 된 항목")
 */
public record PayrollRowResponse(Long memberId, String memberName, StoreMemberStatus memberStatus,
                                 DeductionType deductionType, long workMinutes, long estimatedMinutes,
                                 long overtimeMinutes, long nightMinutes, long holidayMinutes,
                                 long holidayOver8Minutes, BigDecimal weeklyHolidayMinutes, boolean estimated,
                                 Amounts amounts, List<Line> lines, List<PayrollWarning> warnings,
                                 List<ExcludedItem> excludedItems) {

    /** 원 단위. 연장·야간·휴일은 가산분만 */
    public record Amounts(BigDecimal basePay, BigDecimal weeklyHolidayPay, BigDecimal overtimePay,
                          BigDecimal nightPay, BigDecimal holidayPay, BigDecimal grossPay,
                          BigDecimal incomeTax, BigDecimal localIncomeTax, BigDecimal nationalPension,
                          BigDecimal healthInsurance, BigDecimal longTermCare, BigDecimal employmentInsurance,
                          BigDecimal totalDeduction, BigDecimal netPay) {

        static Amounts from(PayrollResult.Amounts a) {
            PayrollResult.Deductions d = a.deductions();
            return new Amounts(a.base(), a.weeklyHoliday(), a.overtime(), a.night(), a.holiday(), a.gross(),
                    d.incomeTax(), d.localIncomeTax(), d.nationalPension(), d.healthInsurance(), d.longTermCare(),
                    d.employmentInsurance(), d.total(), a.net());
        }
    }

    /** 계산 근거 한 줄. 지급 항목은 minutes·hourlyWage·multiplier, 공제는 base·rate */
    public record Line(PayItem item, BigDecimal minutes, BigDecimal hourlyWage, BigDecimal multiplier,
                       BigDecimal base, BigDecimal rate, BigDecimal amount, String note) {

        static Line from(PayrollLine l) {
            return new Line(l.item(), l.minutes(), l.hourlyWage(), l.multiplier(), l.base(), l.rate(), l.amount(), l.note());
        }
    }

    public static PayrollRowResponse of(Long memberId, String memberName, StoreMemberStatus memberStatus,
                                        DeductionType deductionType, PayrollResult r) {
        return new PayrollRowResponse(memberId, memberName, memberStatus, deductionType, r.workMinutes(),
                r.estimatedMinutes(), r.overtimeMinutes(), r.nightMinutes(), r.holidayMinutes(),
                r.holidayOver8Minutes(), r.weeklyHolidayMinutes(), r.estimated(),
                r.amounts() == null ? null : Amounts.from(r.amounts()),
                r.lines().stream().map(Line::from).toList(),
                r.warnings().stream().sorted().toList(), r.excludedItems());
    }
}
