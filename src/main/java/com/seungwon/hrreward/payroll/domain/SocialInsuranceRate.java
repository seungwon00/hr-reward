package com.seungwon.hrreward.payroll.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** 연도별 4대보험 근로자 부담 요율 (플랫폼 표, 근사치). provisional이면 공포 전 잠정 요율 */
@Getter
@Entity
@Table(name = "social_insurance_rates")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SocialInsuranceRate {

    @Id
    @Column(name = "year")
    private Integer year;

    @Column(name = "national_pension_rate", nullable = false, precision = 7, scale = 5)
    private BigDecimal nationalPensionRate;

    @Column(name = "health_insurance_rate", nullable = false, precision = 7, scale = 5)
    private BigDecimal healthInsuranceRate;

    @Column(name = "long_term_care_ratio", nullable = false, precision = 7, scale = 5)
    private BigDecimal longTermCareRatio;

    @Column(name = "employment_insurance_rate", nullable = false, precision = 7, scale = 5)
    private BigDecimal employmentInsuranceRate;

    @Column(name = "provisional", nullable = false)
    private boolean provisional;

    public SocialInsuranceRates toRates() {
        return new SocialInsuranceRates(nationalPensionRate, healthInsuranceRate, longTermCareRatio, employmentInsuranceRate);
    }
}
