import type { Holiday } from '@/api/holidays';
import type { ScheduleYearSummary } from '@/api/schedule';
import { hoursLabel } from '@/lib/schedule';

// 연간 달력 계산. 날짜는 서울 기준 "YYYY-MM-DD" 문자열

/** 서버가 받는 연도 범위 (PublicHolidayService.MIN_YEAR~MAX_YEAR) */
export const MIN_YEAR = 2000;
export const MAX_YEAR = 2100;

/** ?year= 값. 숫자가 아니거나 범위 밖이면 fallback(보통 올해) */
export function yearOf(value: string | null, fallback: number): number {
  if (value === null || !/^\d{4}$/.test(value)) return fallback;
  const year = Number(value);
  return year >= MIN_YEAR && year <= MAX_YEAR ? year : fallback;
}

/**
 * 연도 이동 범위: ◀는 매장을 만든 해까지, ▶는 공휴일 데이터가 있는 마지막 해까지.
 * 모르면(불러오기 전·데이터 없음) 지금 보는 해·올해로 막아 두고, 끝이 시작보다 앞이면 시작에 맞춘다
 */
export function yearBounds(firstYear: number | null | undefined, lastDataYear: number | null | undefined,
  year: number, thisYear: number): { min: number; max: number } {
  const min = firstYear ?? year;
  const max = lastDataYear ?? Math.max(thisYear, year);
  return { min, max: Math.max(min, max) };
}

export const clampYear = (year: number, { min, max }: { min: number; max: number }) => Math.min(max, Math.max(min, year));

/** "2026-01" ~ "2026-12" */
export const monthsOf = (year: number) => Array.from({ length: 12 }, (_, i) => `${year}-${String(i + 1).padStart(2, '0')}`);

/** 근무량 단계: 0 / 1~2 / 3 이상 (배경색 + 숫자로 함께 보인다) */
export type WorkLevel = 'none' | 'low' | 'high';
export const workLevel = (count: number): WorkLevel => (count <= 0 ? 'none' : count <= 2 ? 'low' : 'high');

/** 근무가 있는 날 중 공휴일 수 ("올해 공휴일 근무 N일") */
export function holidayWorkDays(workDates: Iterable<string>, holidays: Holiday[]): number {
  const holidayDates = new Set(holidays.map((h) => h.date));
  let count = 0;
  for (const date of workDates) if (holidayDates.has(date)) count += 1;
  return count;
}

/** "올해 공휴일 근무 N일" / "2027년 공휴일 근무 N일" */
export const holidayWorkLine = (year: number, thisYear: number, days: number) =>
  `${year === thisYear ? '올해' : `${year}년`} 공휴일 근무 ${days}일`;

/** 날짜별 근무 합계 → 연간 달력 칸 (근무량 단계는 근무한 사람 수) */
export function scheduleYearDays(summary: ScheduleYearSummary | null): Map<string, { count: number; label: string }> {
  return new Map((summary?.days ?? []).map((d) => [d.date, {
    count: d.memberCount,
    label: `${d.memberCount}명 근무 · ${hoursLabel(d.minutes)}`,
  }]));
}
