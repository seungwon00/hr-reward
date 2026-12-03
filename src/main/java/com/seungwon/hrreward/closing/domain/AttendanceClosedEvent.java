package com.seungwon.hrreward.closing.domain;

import java.time.YearMonth;

/** 근태 마감 직후(스냅샷 저장 뒤) 같은 트랜잭션에서 발행. 보상 후보 계산이 이 이벤트를 받는다 */
public record AttendanceClosedEvent(Long storeId, Long closingId, YearMonth month) {
}
