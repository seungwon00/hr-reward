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

import java.time.DayOfWeek;

/** 직원 급여 설정. 행이 없는 직원은 defaults(): 공제 없음, 주휴일 미지정 */
@Getter
@Entity
@Table(name = "store_member_pay_profiles")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MemberPayProfile extends BaseTimeEntity {

    @Id
    @Column(name = "store_member_id")
    private Long storeMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "deduction_type", nullable = false, length = 20)
    private DeductionType deductionType = DeductionType.NONE;

    @Enumerated(EnumType.STRING)
    @Column(name = "weekly_holiday", length = 10)
    private DayOfWeek weeklyHoliday;

    private MemberPayProfile(Long storeMemberId) {
        this.storeMemberId = storeMemberId;
    }

    public static MemberPayProfile defaults(Long storeMemberId) {
        return new MemberPayProfile(storeMemberId);
    }

    public void change(DeductionType deductionType, DayOfWeek weeklyHoliday) {
        this.deductionType = deductionType;
        this.weeklyHoliday = weeklyHoliday;
    }
}
