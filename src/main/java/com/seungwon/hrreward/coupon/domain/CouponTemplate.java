package com.seungwon.hrreward.coupon.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
 * 매장 쿠폰 종류 (매장 혜택: 음료, 식사 등). 지급된 쿠폰은 이름·설명을 스냅샷으로 가지므로
 * 여기를 고치거나 중지해도 이미 받은 쿠폰은 그대로다. 삭제하지 않고 중지만 한다.
 * 아이콘만 예외로 스냅샷하지 않는다: 표시용이라 지급된 쿠폰·교환 상품도 종류의 현재 아이콘을 따른다.
 */
@Getter
@Entity
@Table(name = "coupon_templates")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CouponTemplate extends BaseTimeEntity {

    public static final int MAX_VALID_DAYS = 365;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "name", nullable = false, length = 30)
    private String name;

    @Column(name = "description", length = 200)
    private String description;

    // null이면 기본 쿠폰 아이콘. 목록 밖 키는 null로 읽는다 (CouponIconConverter)
    @Convert(converter = CouponIconConverter.class)
    @Column(name = "icon_key", length = 30)
    private CouponIcon icon;

    // 발급일 포함 N일
    @Column(name = "valid_days", nullable = false)
    private int validDays;

    @Column(name = "active", nullable = false)
    private boolean active;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    private CouponTemplate(Store store, User createdBy, String name, String description, int validDays) {
        this.store = store;
        this.createdBy = createdBy;
        this.active = true;
        change(name, description, validDays);
    }

    public static CouponTemplate create(Store store, User createdBy, String name, String description, int validDays) {
        return new CouponTemplate(store, createdBy, name, description, validDays);
    }

    // 앞으로 지급할 쿠폰에만 영향이 있다
    public void change(String name, String description, int validDays) {
        if (validDays < 1 || validDays > MAX_VALID_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "유효 기간은 1~" + MAX_VALID_DAYS + "일이어야 합니다.");
        }
        this.name = name.strip();
        this.description = description == null || description.isBlank() ? null : description.strip();
        this.validDays = validDays;
    }

    // null이면 아이콘을 지워 기본 아이콘으로
    public void changeIcon(CouponIcon icon) {
        this.icon = icon;
    }

    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        this.active = true;
    }

    public void requireActive() {
        if (!active) {
            throw new BusinessException(ErrorCode.COUPON_TEMPLATE_INACTIVE);
        }
    }
}
