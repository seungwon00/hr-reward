package com.seungwon.hrreward.studentattendance.domain;

/** 학생 월 마감 취소: 같은 트랜잭션에서 그 마감의 개근 적립을 되돌린다 */
public record StudentMonthClosingCancelledEvent(Long storeId, Long closingId) {
}
