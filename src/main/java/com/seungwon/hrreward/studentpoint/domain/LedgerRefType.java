package com.seungwon.hrreward.studentpoint.domain;

/** 원장 행의 출처 */
public enum LedgerRefType {
    /** 태블릿 등원·하원 (그때 적립) */
    VISIT,
    /** 학생 월 마감 (개근) */
    STUDENT_CLOSING,
    /** 교환 상품 */
    EXCHANGE_ITEM,
    /** 되돌린 원장 행 (REVERSAL) */
    LEDGER
}
