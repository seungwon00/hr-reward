package com.seungwon.hrreward.payroll.domain;

/**
 * 휴일 종류 (모두 관공서 공휴일이라 휴일 가산은 같다. 출처 확인·운영용 구분)
 * STATUTORY: 법정 공휴일(노동절 포함), SUBSTITUTE: 대체공휴일, ELECTION: 선거일, TEMPORARY: 임시공휴일
 */
public enum HolidayKind {
    STATUTORY, SUBSTITUTE, ELECTION, TEMPORARY
}
