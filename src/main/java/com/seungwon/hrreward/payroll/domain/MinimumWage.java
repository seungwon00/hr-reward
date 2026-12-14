package com.seungwon.hrreward.payroll.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 연도별 시간급 최저임금 (플랫폼 표, 마이그레이션으로만 바뀐다) */
@Getter
@Entity
@Table(name = "minimum_wages")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MinimumWage {

    @Id
    @Column(name = "year")
    private Integer year;

    @Column(name = "hourly_wage", nullable = false, precision = 10, scale = 0)
    private BigDecimal hourlyWage;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;
}
