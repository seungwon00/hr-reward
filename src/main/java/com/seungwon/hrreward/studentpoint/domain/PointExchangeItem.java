package com.seungwon.hrreward.studentpoint.domain;

import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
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

/**
 * 포인트 교환 상품: 기존 쿠폰 종류(이름·설명·유효 기간) + 필요 포인트. 삭제하지 않고 끈다
 */
@Getter
@Entity
@Table(name = "point_exchange_items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointExchangeItem extends BaseTimeEntity {

    public static final int MAX_PRICE = 1_000_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_template_id", nullable = false, updatable = false)
    private CouponTemplate template;

    @Column(name = "price", nullable = false)
    private int price;

    @Column(name = "active", nullable = false)
    private boolean active;

    public static PointExchangeItem create(CouponTemplate template, int price) {
        PointExchangeItem item = new PointExchangeItem();
        item.store = template.getStore();
        item.template = template;
        item.active = true;
        item.changePrice(price);
        return item;
    }

    public void changePrice(int price) {
        if (price < 1 || price > MAX_PRICE) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "필요 포인트는 1~" + MAX_PRICE + "점이어야 합니다.");
        }
        this.price = price;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    /** 지금 바꿀 수 있나: 상품과 쿠폰 종류가 모두 켜져 있어야 한다 */
    public boolean isAvailable() {
        return active && template.isActive();
    }
}
