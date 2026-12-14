package com.seungwon.hrreward.payroll.domain;

import java.math.BigDecimal;

/**
 * 4대보험 근로자 부담 요율 (연도별 표, 근사치).
 * 장기요양은 보수가 아니라 건강보험료에 longTermCareRatio를 곱한다
 */
public record SocialInsuranceRates(BigDecimal nationalPension, BigDecimal healthInsurance,
                                   BigDecimal longTermCareRatio, BigDecimal employmentInsurance) {
}
