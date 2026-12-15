package com.seungwon.hrreward.studentpoint.domain;

/** 포인트 원장 행 종류 */
public enum LedgerType {
    /** 보상 규칙 적립 (award_key로 멱등) */
    EARN_RULE,
    /** 원장·실장 수동 지급 (사유 필수) */
    EARN_MANUAL,
    /** 원장·실장 수동 차감 (사유 필수) */
    ADJUST,
    /** 교환 상품으로 쿠폰을 받으며 차감 */
    SPEND_EXCHANGE,
    /** 다른 행 되돌리기 (적립 취소, 교환 쿠폰 취소 환불) */
    REVERSAL
}
