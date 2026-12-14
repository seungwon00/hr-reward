package com.seungwon.hrreward.payroll.domain;

import com.seungwon.hrreward.closing.domain.AttendanceClosing;
import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 월 마감 때 확정한 직원 한 명의 급여 = 임금명세서 (근로기준법 제48조 제2항, 시행령 제27조의2).
 * 마감 요약 스냅샷처럼 INSERT만 하고 바꾸거나 지우지 않는다. 마감이 취소되면 행은 남고 isCancelled()가 true.
 * 근로자 특정 정보는 생년월일이 없어 성명 + 사원번호(store_member_id)로 한다
 */
@Getter
@Entity
@Table(name = "payroll_statements")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PayrollStatement extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "closing_id", nullable = false, updatable = false)
    private AttendanceClosing closing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_member_id", nullable = false, updatable = false)
    private StoreMember member;

    @Column(name = "member_name", nullable = false, updatable = false, length = 50)
    private String memberName;

    @Column(name = "period_start", nullable = false, updatable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false, updatable = false)
    private LocalDate periodEnd;

    @Column(name = "pay_date", nullable = false, updatable = false)
    private LocalDate payDate;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private LocalDateTime issuedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "workforce_size", nullable = false, updatable = false, length = 20)
    private WorkforceSize workforceSize;

    @Enumerated(EnumType.STRING)
    @Column(name = "deduction_type", nullable = false, updatable = false, length = 20)
    private DeductionType deductionType;

    @Column(name = "work_minutes", nullable = false, updatable = false)
    private int workMinutes;

    @Column(name = "estimated_minutes", nullable = false, updatable = false)
    private int estimatedMinutes;

    @Column(name = "overtime_minutes", nullable = false, updatable = false)
    private int overtimeMinutes;

    @Column(name = "night_minutes", nullable = false, updatable = false)
    private int nightMinutes;

    @Column(name = "holiday_minutes", nullable = false, updatable = false)
    private int holidayMinutes;

    @Column(name = "holiday_over8_minutes", nullable = false, updatable = false)
    private int holidayOver8Minutes;

    @Column(name = "weekly_holiday_minutes", nullable = false, updatable = false, precision = 9, scale = 2)
    private BigDecimal weeklyHolidayMinutes;

    @Column(name = "base_pay", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal basePay;

    @Column(name = "weekly_holiday_pay", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal weeklyHolidayPay;

    @Column(name = "overtime_pay", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal overtimePay;

    @Column(name = "night_pay", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal nightPay;

    @Column(name = "holiday_pay", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal holidayPay;

    @Column(name = "gross_pay", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal grossPay;

    @Column(name = "income_tax", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal incomeTax;

    @Column(name = "local_income_tax", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal localIncomeTax;

    @Column(name = "national_pension", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal nationalPension;

    @Column(name = "health_insurance", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal healthInsurance;

    @Column(name = "long_term_care", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal longTermCare;

    @Column(name = "employment_insurance", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal employmentInsurance;

    @Column(name = "total_deduction", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal totalDeduction;

    @Column(name = "net_pay", nullable = false, updatable = false, precision = 15, scale = 0)
    private BigDecimal netPay;

    @Column(name = "insurance_rates_provisional", nullable = false, updatable = false)
    private boolean insuranceRatesProvisional;

    // ExcludedItem 이름을 쉼표로 이은 값 ("반영 안 된 항목"), 없으면 빈 문자열
    @Column(name = "excluded_items", nullable = false, updatable = false, length = 200)
    private String excludedItems;

    @OneToMany(mappedBy = "statement", cascade = CascadeType.PERSIST)
    @OrderBy("lineOrder")
    private List<PayrollStatementLine> lines = new ArrayList<>();

    /** 금액이 계산된 결과(시급이 있는 직원)만 명세서로 만든다 */
    public static PayrollStatement issue(AttendanceClosing closing, StoreMember member, LocalDate payDate,
                                         WorkforceSize workforceSize, DeductionType deductionType,
                                         boolean insuranceRatesProvisional, PayrollResult result) {
        if (result.amounts() == null) {
            throw new IllegalArgumentException("시급이 없는 직원은 명세서를 만들지 않는다");
        }
        PayrollStatement s = new PayrollStatement();
        s.store = closing.getStore();
        s.closing = closing;
        s.member = member;
        s.memberName = member.getUser().getName();
        s.periodStart = closing.getPeriodStart();
        s.periodEnd = closing.getPeriodEnd();
        s.payDate = payDate;
        s.issuedAt = closing.getClosedAt();
        s.workforceSize = workforceSize;
        s.deductionType = deductionType;
        s.workMinutes = Math.toIntExact(result.workMinutes());
        s.estimatedMinutes = Math.toIntExact(result.estimatedMinutes());
        s.overtimeMinutes = Math.toIntExact(result.overtimeMinutes());
        s.nightMinutes = Math.toIntExact(result.nightMinutes());
        s.holidayMinutes = Math.toIntExact(result.holidayMinutes());
        s.holidayOver8Minutes = Math.toIntExact(result.holidayOver8Minutes());
        s.weeklyHolidayMinutes = result.weeklyHolidayMinutes();
        PayrollResult.Amounts a = result.amounts();
        PayrollResult.Deductions d = a.deductions();
        s.basePay = a.base();
        s.weeklyHolidayPay = a.weeklyHoliday();
        s.overtimePay = a.overtime();
        s.nightPay = a.night();
        s.holidayPay = a.holiday();
        s.grossPay = a.gross();
        s.incomeTax = d.incomeTax();
        s.localIncomeTax = d.localIncomeTax();
        s.nationalPension = d.nationalPension();
        s.healthInsurance = d.healthInsurance();
        s.longTermCare = d.longTermCare();
        s.employmentInsurance = d.employmentInsurance();
        s.totalDeduction = d.total();
        s.netPay = a.net();
        s.insuranceRatesProvisional = insuranceRatesProvisional;
        s.excludedItems = result.excludedItems().stream().map(Enum::name).collect(Collectors.joining(","));
        for (PayrollLine line : result.lines()) {
            s.lines.add(new PayrollStatementLine(s, s.lines.size() + 1, line));
        }
        return s;
    }

    /** 이 명세서를 만든 마감이 취소됐다 (직원에게는 보이지 않고 사장님 목록에만 "취소됨") */
    public boolean isCancelled() {
        return closing.isCancelled();
    }

    public boolean isEstimated() {
        return estimatedMinutes > 0;
    }

    public List<ExcludedItem> excludedItemList() {
        return excludedItems.isEmpty() ? List.of()
                : Arrays.stream(excludedItems.split(",")).map(ExcludedItem::valueOf).toList();
    }
}
