package com.seungwon.hrreward.payroll.domain;

/** 계산은 하되 사장님에게 알려야 하는 것 (막지 않는다) */
public enum PayrollWarning {
    /** 시급이 없는 날의 근무가 있다. 금액을 계산하지 않는다 */
    WAGE_NOT_SET,
    /** 시급이 그 해 최저임금보다 낮은 날이 있다 (최저임금법 제6조) */
    BELOW_MINIMUM_WAGE,
    /** 최저임금 표에 없는 해의 근무가 있어 비교하지 못했다 */
    MINIMUM_WAGE_UNKNOWN,
    /** 5인 이상 여부를 고르지 않아 가산 없이 계산했다 */
    WORKFORCE_SIZE_NOT_SET,
    /** 퇴근 누락을 일정 종료까지 일한 것으로 추정했다 (금액에 추정 포함) */
    MISSING_CLOCK_OUT_ESTIMATED,
    /** 일정 외 근무의 퇴근 누락은 추정할 수 없어 0으로 계산했다 */
    UNSCHEDULED_MISSING_CLOCK_OUT,
    /** 아직 지나지 않은 근무가 있는 주의 주휴수당을 개근 예정으로 넣었다 */
    WEEKLY_HOLIDAY_PENDING,
    /** 주 52시간을 넘은 주가 있다 (근로기준법 제53조) */
    OVER_52_HOURS,
    /** 4대보험인데 월 60시간 미만이다 (실제로는 가입 대상이 아닐 수 있음, 근사치) */
    INSURANCE_UNDER_60_HOURS,
    /** 4대보험 요율 표가 없는 해라 보험료를 0으로 두었다 */
    INSURANCE_RATES_UNKNOWN
}
