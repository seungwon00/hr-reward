package com.seungwon.hrreward.closing.domain;

/** 근태 마감 취소 직후 같은 트랜잭션에서 발행. 대기 중인 보상 후보를 무효 처리한다 */
public record AttendanceClosingCancelledEvent(Long storeId, Long closingId) {
}
