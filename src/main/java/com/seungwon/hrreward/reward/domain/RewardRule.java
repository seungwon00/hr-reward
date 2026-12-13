package com.seungwon.hrreward.reward.domain;

import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.user.domain.User;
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

/**
 * 월 보상 규칙. 마감 때 켜진 규칙으로 보상 후보를 계산하고, 후보에는 조건과 쿠폰을 스냅샷한다.
 * 그래서 규칙을 고치거나 꺼도 이미 계산된 후보는 그대로다. 삭제하지 않고 끄기만 한다.
 */
@Getter
@Entity
@Table(name = "reward_rules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardRule extends BaseTimeEntity {

    public static final int MAX_QUANTITY = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private RewardRuleType type;

    @Column(name = "name", nullable = false, length = 30)
    private String name;

    @Column(name = "min_schedule_count")
    private Integer minScheduleCount;

    @Column(name = "min_work_minutes")
    private Integer minWorkMinutes;

    @Column(name = "min_cover_count")
    private Integer minCoverCount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_template_id", nullable = false)
    private CouponTemplate couponTemplate;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "active", nullable = false)
    private boolean active;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    private RewardRule(Store store, User createdBy, RewardRuleType type) {
        this.store = store;
        this.createdBy = createdBy;
        this.type = type;
        this.active = true;
    }

    public static RewardRule create(Store store, User createdBy, String name, RewardCondition condition,
                                    CouponTemplate couponTemplate, int quantity) {
        RewardRule rule = new RewardRule(store, createdBy, condition.type());
        rule.change(name, condition, couponTemplate, quantity);
        return rule;
    }

    // 다음 마감부터 반영된다. 중지된 쿠폰 종류는 고를 수 없다.
    // 유형은 바꿀 수 없다 (조건의 의미가 달라지므로 다른 유형은 새 규칙으로)
    public void change(String name, RewardCondition condition, CouponTemplate couponTemplate, int quantity) {
        if (condition.type() != type) {
            throw new BusinessException(ErrorCode.REWARD_RULE_TYPE_NOT_CHANGEABLE);
        }
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new BusinessException(ErrorCode.REWARD_RULE_INVALID, "1인당 장수는 1~" + MAX_QUANTITY + "장이어야 합니다.");
        }
        couponTemplate.requireActive();
        this.name = name.strip();
        this.minScheduleCount = condition.minScheduleCount();
        this.minWorkMinutes = condition.minWorkMinutes();
        this.minCoverCount = condition.minCoverCount();
        this.couponTemplate = couponTemplate;
        this.quantity = quantity;
    }

    public RewardCondition condition() {
        return new RewardCondition(type, minScheduleCount, minWorkMinutes, minCoverCount);
    }

    public void activate() {
        couponTemplate.requireActive();
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
