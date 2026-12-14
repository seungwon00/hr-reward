package com.seungwon.hrreward.payroll.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

/**
 * 한 직원 한 달 급여 계산 입력.
 * - worked·scheduled: 그 달 + 그 달과 걸친 주의 앞뒤 날까지 (연장 누적·주휴 판정에 필요). 금액은 귀속일이 그 달인 것만
 * - holidays: 관공서 공휴일(대체·임시 포함)과 근로자의 날
 * - weeklyHoliday: 그 직원의 주휴일 요일. null이면 지정 안 함 (주휴일 근로 가산을 따지지 않는다)
 * - workforceSize: null이면 아직 안 고름 → 가산 없이 계산하고 경고
 * - insuranceRates: 그 달이 속한 해의 4대보험 요율 (4대보험 공제일 때만 필요)
 * - employedUntil: 퇴사한 직원의 마지막 재직일. null이면 재직 중
 * - unscheduledMissingClockOuts: 추정할 수 없어 0으로 둔 일정 외 근무의 퇴근 누락 건수
 */
public record PayrollInput(YearMonth month, List<WorkedShift> worked, List<ScheduledShift> scheduled,
                           WageTable wages, MinimumWageTable minimumWages, Set<LocalDate> holidays,
                           DayOfWeek weeklyHoliday, WorkforceSize workforceSize, DeductionType deductionType,
                           SocialInsuranceRates insuranceRates, LocalDate employedUntil,
                           int unscheduledMissingClockOuts) {
}
