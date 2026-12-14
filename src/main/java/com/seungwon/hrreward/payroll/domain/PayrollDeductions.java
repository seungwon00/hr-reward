package com.seungwon.hrreward.payroll.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 지급 총액에서 빼는 공제 (설계 3.6). 각 금액은 10원 미만을 버린다 (끝수 처리, 확인 필요).
 * - 3.3%: 소득세 = 총액 × 3%, 지방소득세 = 소득세 × 10% (소득세법 제129조 제1항 제3호, 지방세법 제103조의13)
 * - 4대보험 근사: 국민연금·건강·고용 = 총액 × 요율, 장기요양 = 건강보험료 × 비율. 상·하한, 월 60시간 기준은 무시
 */
public final class PayrollDeductions {

    static final BigDecimal BUSINESS_INCOME_TAX_RATE = new BigDecimal("0.03");
    static final BigDecimal LOCAL_INCOME_TAX_RATIO = new BigDecimal("0.1");

    private PayrollDeductions() {
    }

    public record Result(PayrollResult.Deductions deductions, List<PayrollLine> lines) {
    }

    /** rates는 4대보험일 때만 쓴다. 4대보험인데 rates가 null이면 null을 돌려준다 (요율 미등록) */
    public static Result compute(BigDecimal gross, DeductionType type, SocialInsuranceRates rates) {
        return switch (type) {
            case NONE -> new Result(PayrollResult.Deductions.NONE, List.of());
            case BUSINESS_INCOME -> businessIncome(gross);
            case SOCIAL_INSURANCE -> rates == null ? null : socialInsurance(gross, rates);
        };
    }

    private static Result businessIncome(BigDecimal gross) {
        BigDecimal incomeTax = floorToTen(gross.multiply(BUSINESS_INCOME_TAX_RATE));
        BigDecimal localTax = floorToTen(incomeTax.multiply(LOCAL_INCOME_TAX_RATIO));
        List<PayrollLine> lines = List.of(
                PayrollLine.deduction(PayItem.INCOME_TAX, gross, BUSINESS_INCOME_TAX_RATE, incomeTax, "지급 총액 × 3%"),
                PayrollLine.deduction(PayItem.LOCAL_INCOME_TAX, incomeTax, LOCAL_INCOME_TAX_RATIO, localTax, "소득세 × 10%"));
        return new Result(new PayrollResult.Deductions(incomeTax, localTax, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO), lines);
    }

    private static Result socialInsurance(BigDecimal gross, SocialInsuranceRates rates) {
        BigDecimal pension = floorToTen(gross.multiply(rates.nationalPension()));
        BigDecimal health = floorToTen(gross.multiply(rates.healthInsurance()));
        BigDecimal longTermCare = floorToTen(health.multiply(rates.longTermCareRatio()));
        BigDecimal employment = floorToTen(gross.multiply(rates.employmentInsurance()));
        List<PayrollLine> lines = new ArrayList<>();
        lines.add(PayrollLine.deduction(PayItem.NATIONAL_PENSION, gross, rates.nationalPension(), pension, "지급 총액 × 요율 (근사치)"));
        lines.add(PayrollLine.deduction(PayItem.HEALTH_INSURANCE, gross, rates.healthInsurance(), health, "지급 총액 × 요율 (근사치)"));
        lines.add(PayrollLine.deduction(PayItem.LONG_TERM_CARE, health, rates.longTermCareRatio(), longTermCare, "건강보험료 × 비율 (근사치)"));
        lines.add(PayrollLine.deduction(PayItem.EMPLOYMENT_INSURANCE, gross, rates.employmentInsurance(), employment, "지급 총액 × 요율 (근사치)"));
        return new Result(new PayrollResult.Deductions(BigDecimal.ZERO, BigDecimal.ZERO, pension, health,
                longTermCare, employment), lines);
    }

    /** 10원 미만 버림 */
    static BigDecimal floorToTen(BigDecimal amount) {
        return amount.movePointLeft(1).setScale(0, RoundingMode.FLOOR).movePointRight(1).setScale(0, RoundingMode.UNNECESSARY);
    }
}
