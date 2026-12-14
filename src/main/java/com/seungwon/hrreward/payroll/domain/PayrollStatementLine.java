package com.seungwon.hrreward.payroll.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 명세서 "계산 방법" 한 줄 (근로기준법 시행령 제27조의2 제5호). 계산 엔진의 PayrollLine을 그대로 옮긴 스냅샷.
 * 지급 줄은 시간 수(minutes)·시급·배율, 공제 줄은 공제 기준 금액(baseAmount)·요율
 */
@Getter
@Entity
@Table(name = "payroll_statement_lines")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PayrollStatementLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "statement_id", nullable = false, updatable = false)
    private PayrollStatement statement;

    @Column(name = "line_order", nullable = false, updatable = false)
    private int lineOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "item", nullable = false, updatable = false, length = 30)
    private PayItem item;

    @Column(name = "minutes", updatable = false, precision = 9, scale = 2)
    private BigDecimal minutes;

    @Column(name = "hourly_wage", updatable = false, precision = 10, scale = 0)
    private BigDecimal hourlyWage;

    @Column(name = "multiplier", updatable = false, precision = 4, scale = 2)
    private BigDecimal multiplier;

    @Column(name = "base_amount", updatable = false, precision = 15, scale = 0)
    private BigDecimal baseAmount;

    @Column(name = "rate", updatable = false, precision = 7, scale = 5)
    private BigDecimal rate;

    @Column(name = "amount", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal amount;

    @Column(name = "note", nullable = false, updatable = false, length = 200)
    private String note;

    PayrollStatementLine(PayrollStatement statement, int lineOrder, PayrollLine line) {
        this.statement = statement;
        this.lineOrder = lineOrder;
        this.item = line.item();
        this.minutes = line.minutes();
        this.hourlyWage = line.hourlyWage();
        this.multiplier = line.multiplier();
        this.baseAmount = line.base();
        this.rate = line.rate();
        this.amount = line.amount();
        this.note = line.note();
    }
}
