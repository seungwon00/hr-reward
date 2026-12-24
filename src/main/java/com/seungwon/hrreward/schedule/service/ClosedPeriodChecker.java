package com.seungwon.hrreward.schedule.service;

import java.time.LocalDate;
import java.util.List;

/**
 * 근태가 마감된 날짜인지 확인하는 포트. 구현은 closing 도메인에 있다.
 * closing → attendance → schedule 방향으로 의존하므로, schedule은 closing 클래스를 직접 알지 않고 이 인터페이스만 쓴다.
 */
public interface ClosedPeriodChecker {

    // [from, to] 중 하루라도 활성 마감에 속하는지
    boolean isClosed(Long storeId, LocalDate from, LocalDate to);

    // 그 해에 활성 마감이 걸린 달 (1~12, 오름차순). 연간 달력 자물쇠 표시용
    List<Integer> closedMonths(Long storeId, int year);
}
