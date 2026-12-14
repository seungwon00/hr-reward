package com.seungwon.hrreward.payroll.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * 매장 급여 설정. 행이 없는 매장은 defaults(): 5인 이상 여부 미선택(가산 없이 계산 + 경고), 직원 예상 급여 공개,
 * 다음 달 10일 지급.
 * store 도메인이 급여 개념에 의존하지 않도록 stores 컬럼이 아니라 별도 표로 둔다
 */
@Getter
@Entity
@Table(name = "store_pay_settings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StorePaySettings extends BaseTimeEntity {

    @Id
    @Column(name = "store_id")
    private Long storeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "workforce_size", length = 20)
    private WorkforceSize workforceSize;

    @Column(name = "payroll_visible_to_employees", nullable = false)
    private boolean payrollVisibleToEmployees = true;

    // 임금 지급일 (1~31, 그 달에 없는 날이면 말일)
    @Column(name = "pay_day", nullable = false)
    private int payDay = 10;

    // 0 = 그 달, 1 = 다음 달에 지급
    @Column(name = "pay_month_offset", nullable = false)
    private int payMonthOffset = 1;

    private StorePaySettings(Long storeId) {
        this.storeId = storeId;
    }

    public static StorePaySettings defaults(Long storeId) {
        return new StorePaySettings(storeId);
    }

    public void change(WorkforceSize workforceSize, boolean payrollVisibleToEmployees, int payDay, int payMonthOffset) {
        if (payDay < 1 || payDay > 31 || payMonthOffset < 0 || payMonthOffset > 1) {
            throw new IllegalArgumentException("지급일은 1~31일, 지급 달은 0(그 달) 또는 1(다음 달)");
        }
        this.workforceSize = workforceSize;
        this.payrollVisibleToEmployees = payrollVisibleToEmployees;
        this.payDay = payDay;
        this.payMonthOffset = payMonthOffset;
    }

    /** 그 달 임금의 지급 예정일. 지급일이 그 달에 없으면(예: 31일, 2월) 말일 */
    public LocalDate payDateOf(YearMonth month) {
        YearMonth payMonth = month.plusMonths(payMonthOffset);
        return payMonth.atDay(Math.min(payDay, payMonth.lengthOfMonth()));
    }
}
