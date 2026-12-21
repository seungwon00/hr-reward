package com.seungwon.hrreward.coupon.dto.response;

import com.seungwon.hrreward.coupon.domain.CouponIcon;
import com.seungwon.hrreward.coupon.domain.CouponTemplate;

import java.time.LocalDateTime;

public record CouponTemplateResponse(Long templateId, String name, String description, String iconKey,
                                     int validDays, boolean active, LocalDateTime createdAt) {

    public static CouponTemplateResponse from(CouponTemplate template) {
        return new CouponTemplateResponse(template.getId(), template.getName(), template.getDescription(),
                CouponIcon.keyOf(template.getIcon()), template.getValidDays(), template.isActive(), template.getCreatedAt());
    }
}
