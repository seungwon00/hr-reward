package com.seungwon.hrreward.studentattendance.domain;

import java.time.YearMonth;
import java.util.List;

/** 학생 월 마감: 같은 트랜잭션에서 개근 보상을 적립한다 */
public record StudentMonthClosedEvent(Long storeId, Long closingId, YearMonth month, List<Long> perfectStudentIds) {
}
