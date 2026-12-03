import type { Schedule } from '@/api/schedule';
import { monthGrid, monthOf } from '@/lib/calendar';
import { addDays, businessDate, totalWorkMinutes } from '@/lib/schedule';

// 근무표 "아래로 끌어서 여러 주 펼치기" 계산. 날짜는 서울 기준 "YYYY-MM-DD", 월은 "YYYY-MM"

/**
 * 주(월요일 시작)가 속한 달: 그 주 목요일이 있는 달 (ISO 주와 같은 규칙).
 * 달을 걸친 주도 한 달에만 속한다. 예) 2026-11-30(월) ~ 12-06 주는 12월
 */
export const monthOfWeek = (weekStart: string) => monthOf(addDays(weekStart, 3));

/** 이 주부터 같은 달의 마지막 주까지 몇 주인지 (최소 1). 펼칠 수 있는 최대 주 수 */
export function maxExpandWeeks(weekStart: string): number {
  const month = monthOfWeek(weekStart);
  let weeks = 1;
  while (monthOfWeek(addDays(weekStart, weeks * 7)) === month) weeks++;
  return weeks;
}

export const clampWeeks = (weeks: number, max: number) => Math.min(Math.max(1, Math.round(weeks)), max);

/** 펼친 주들의 시작일(월요일) */
export const expandedWeekStarts = (weekStart: string, weeks: number) =>
  Array.from({ length: weeks }, (_, i) => addDays(weekStart, i * 7));

/**
 * 한 번에 조회할 기간: 그 달 1일이 속한 주 월요일 ~ 말일이 속한 주 일요일 (최대 6주 = 42일, API 한도 안).
 * 펼칠 수 있는 모든 주와 "이번 달 합계"에 필요한 날짜(1일 ~ 말일)를 모두 포함한다
 */
export function boardRange(weekStart: string): { from: string; to: string } {
  const grid = monthGrid(monthOfWeek(weekStart));
  return { from: grid[0], to: grid[grid.length - 1] };
}

/** 한 직원의 주간 실근무 합계(휴게 제외). 주휴는 주마다 따로 판단한다 */
export const weekWorkMinutes = (schedules: Schedule[], memberId: number, weekStart: string) =>
  totalWorkMinutes(schedules.filter((s) => {
    const date = businessDate(s.startAt);
    return s.memberId === memberId && date >= weekStart && date <= addDays(weekStart, 6);
  }));

/** 한 직원의 달 실근무 합계(휴게 제외). 근무는 시작한 날의 달에 속한다 */
export const monthWorkMinutes = (schedules: Schedule[], memberId: number, month: string) =>
  totalWorkMinutes(schedules.filter((s) => s.memberId === memberId && monthOf(businessDate(s.startAt)) === month));

/**
 * 끌기를 놓았을 때 맞출 주 수: 누적 높이(1주, 2주, ... 펼쳤을 때 높이) 중 현재 높이에 가장 가까운 것.
 * 같은 거리면 적은 쪽
 */
export function nearestWeekCount(cumulativeHeights: number[], height: number): number {
  let best = 0;
  cumulativeHeights.forEach((h, i) => {
    if (Math.abs(h - height) < Math.abs(cumulativeHeights[best] - height)) best = i;
  });
  return best + 1;
}

export const EXPANDED_WEEKS_KEY = 'hr-reward.scheduleBoard.expandedWeeks';
const MAX_STORED_WEEKS = 6;

/** 저장된 펼친 주 수. 저장소를 못 쓰거나 값이 이상하면 1주 */
export function readExpandedWeeks(): number {
  try {
    const saved = Number(globalThis.localStorage?.getItem(EXPANDED_WEEKS_KEY));
    return Number.isInteger(saved) && saved >= 1 && saved <= MAX_STORED_WEEKS ? saved : 1;
  } catch {
    return 1;
  }
}

/** 저장 실패(용량 초과, 차단)는 무시한다 */
export function writeExpandedWeeks(weeks: number): void {
  try {
    globalThis.localStorage?.setItem(EXPANDED_WEEKS_KEY, String(weeks));
  } catch {
    // 기억하지 못해도 동작에는 문제없다
  }
}
