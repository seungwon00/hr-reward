package com.seungwon.hrreward.payroll.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import java.time.LocalDate;

/**
 * 시급 이력 한 행: effectiveFrom 0시부터 적용. member가 null이면 매장 기본 시급.
 * 직원 행의 hourlyWage가 null이면 이 날부터 매장 기본을 따른다 (덮어쓰기 해제). 대상·날짜는 바꾸지 않고 금액만 바꾼다
 */
@Getter
@Entity
@Table(name = "hourly_wages")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HourlyWage extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_member_id", updatable = false)
    private StoreMember member;

    @Column(name = "hourly_wage", precision = 10, scale = 0)
    private BigDecimal hourlyWage;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private LocalDate effectiveFrom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    // DB 생성 컬럼 COALESCE(store_member_id, 0): 같은 대상·같은 날 하나를 보장하는 유니크용 (읽기 전용)
    @Column(name = "member_key", insertable = false, updatable = false)
    private Long memberKey;

    private HourlyWage(Store store, StoreMember member, BigDecimal hourlyWage, LocalDate effectiveFrom, User createdBy) {
        this.store = store;
        this.member = member;
        this.effectiveFrom = effectiveFrom;
        this.createdBy = createdBy;
        changeWage(hourlyWage);
    }

    /** member가 null이면 매장 기본 시급 (금액 필수) */
    public static HourlyWage create(Store store, StoreMember member, BigDecimal hourlyWage, LocalDate effectiveFrom,
                                    User createdBy) {
        return new HourlyWage(store, member, hourlyWage, effectiveFrom, createdBy);
    }

    public void changeWage(BigDecimal hourlyWage) {
        if (member == null && hourlyWage == null) {
            throw new BusinessException(ErrorCode.MEMBER_WAGE_CLEAR_INVALID);
        }
        this.hourlyWage = hourlyWage;
    }

    public boolean isStoreDefault() {
        return member == null;
    }
}
