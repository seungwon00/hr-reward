package com.seungwon.hrreward.payroll.dto.response;

import java.util.List;

/**
 * 그 해 관공서 공휴일 + 공휴일 데이터가 있는 마지막 연도 (표가 비었으면 null).
 * 데이터가 없는 해는 공휴일 표시가 빠지므로 웹이 연간 달력을 lastDataYear까지만 넘기게 한다
 */
public record HolidayYearResponse(int year, Integer lastDataYear, List<HolidayResponse> holidays) {
}
