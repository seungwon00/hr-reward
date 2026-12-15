package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.studentpoint.domain.PointExchangeItem;

/**
 * 교환 상품. available = 상품과 쿠폰 종류가 모두 켜져 있어 지금 바꿀 수 있음
 */
public record ExchangeItemResponse(Long itemId, Long templateId, String name, String description, int validDays,
                                   int price, boolean active, boolean available) {

    public static ExchangeItemResponse from(PointExchangeItem i) {
        return new ExchangeItemResponse(i.getId(), i.getTemplate().getId(), i.getTemplate().getName(),
                i.getTemplate().getDescription(), i.getTemplate().getValidDays(), i.getPrice(), i.isActive(),
                i.isAvailable());
    }
}
