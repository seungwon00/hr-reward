package com.seungwon.hrreward.coupon.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.extern.slf4j.Slf4j;

/**
 * icon_key ↔ CouponIcon. DB에 목록 밖 키가 있어도(지운 키, 직접 넣은 값) 화면이 깨지지 않게
 * 예외 대신 null(기본 아이콘)로 읽고 경고만 남긴다. @Enumerated(STRING)은 이때 조회 자체가 실패한다
 */
@Slf4j
@Converter
public class CouponIconConverter implements AttributeConverter<CouponIcon, String> {

    @Override
    public String convertToDatabaseColumn(CouponIcon icon) {
        return icon == null ? null : icon.name();
    }

    @Override
    public CouponIcon convertToEntityAttribute(String key) {
        if (key == null) {
            return null;
        }
        try {
            return CouponIcon.valueOf(key);
        } catch (IllegalArgumentException e) {
            log.warn("Unknown coupon icon key '{}' read as default icon", key);
            return null;
        }
    }
}
