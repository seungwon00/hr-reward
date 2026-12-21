package com.seungwon.hrreward.coupon.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;

/**
 * 쿠폰 종류·학생 보상 규칙 아이콘 허용 목록 (docs/design/ui-refresh.md 6.3). 표시용이라 법적 의미는 없다.
 * DB에는 CHECK 없이 키 문자열로 저장하고 여기서 검증한다. 키가 없으면(null) 화면이 기본 아이콘을 쓴다.
 * <p>
 * 규칙: 키는 지우거나 이름을 바꾸지 말고 <b>추가만</b> 한다. DB에 이미 저장된 키이고 웹도 같은 키로 그림을 고른다.
 * (그래도 목록 밖 키를 만나면 CouponIconConverter가 null로 읽어 화면은 깨지지 않는다)
 */
public enum CouponIcon {
    SNACK, CANDY, ICE_CREAM, DRINK, COFFEE, MILK, BREAD, SANDWICH, PIZZA, MEAL, FRUIT,
    STATIONERY, NOTEBOOK, BOOK, STICKER, GAME_TIME, PUZZLE, MUSIC, ART,
    GIFT_CARD, GIFT, TROPHY, MEDAL, STAR, TIME_OFF, HEART;

    /** 요청의 iconKey → 아이콘. 비었으면 null(기본 아이콘), 목록 밖이면 400 */
    public static CouponIcon fromKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            return valueOf(key.strip());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "지원하지 않는 아이콘입니다.");
        }
    }

    /** 응답용 키 (없으면 null) */
    public static String keyOf(CouponIcon icon) {
        return icon == null ? null : icon.name();
    }
}
