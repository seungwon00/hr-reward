import type { ClosedPeriod, MemberSummary } from '@/api/closing';
import { clockTime } from '@/lib/attendance';
import { dayLabel } from '@/lib/schedule';

// 근태 마감 화면 계산. 날짜는 서울 기준 "YYYY-MM-DD" 문자열 비교로 다룬다

/** 마감된 날인지 (근무는 시작한 날, 일정 외 근무는 출근한 날에 귀속) */
export const isClosedDate = (date: string, periods: ClosedPeriod[]) =>
  periods.some((p) => p.periodStart <= date && date <= p.periodEnd);

/** 미퇴근 합계. 마감 전 미리보기에서 강조한다 */
export const totalMissingClockOuts = (summaries: MemberSummary[]) =>
  summaries.reduce((sum, s) => sum + s.missingClockOutCount, 0);

/** "1/7 (월) 09:00" */
export const dateTimeLabel = (dateTime: string) => `${dayLabel(dateTime.slice(0, 10))} ${clockTime(dateTime)}`;
