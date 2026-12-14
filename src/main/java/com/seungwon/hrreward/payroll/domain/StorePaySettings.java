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

/**
 * 매장 급여 설정. 행이 없는 매장은 defaults(): 5인 이상 여부 미선택(가산 없이 계산 + 경고), 직원 예상 급여 공개.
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

    private StorePaySettings(Long storeId) {
        this.storeId = storeId;
    }

    public static StorePaySettings defaults(Long storeId) {
        return new StorePaySettings(storeId);
    }

    public void change(WorkforceSize workforceSize, boolean payrollVisibleToEmployees) {
        this.workforceSize = workforceSize;
        this.payrollVisibleToEmployees = payrollVisibleToEmployees;
    }
}
