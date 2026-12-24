package com.seungwon.hrreward.schedule.dto.response;

import java.time.LocalDate;
import java.util.List;

/**
 * 연간 달력용 날짜별 근무 합계 (근무 상세는 주지 않는다). 근무가 없는 날은 days에서 빠진다.
 * 날짜는 근무 시작일 기준이라 야간 근무는 시작한 날에만 센다.
 *
 * @param storeFirstYear 매장을 만든 해 (연도 이동의 ◀ 끝)
 * @param closedMonths   근태가 마감된 달 (1~12)
 */
public record ScheduleYearSummaryResponse(int year, int storeFirstYear, List<Day> days, List<Integer> closedMonths) {

    public record Day(LocalDate date, int shiftCount, int memberCount, long minutes) {
    }
}
