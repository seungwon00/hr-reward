import type { WorkItem } from '@/api/attendance';
import { itemDate } from '@/lib/attendance';
import { addDays, weekStartOf } from '@/lib/schedule';

// 월간 달력 계산. 날짜는 서울 기준 "YYYY-MM-DD", 월은 "YYYY-MM" 문자열로만 다룬다

export const CALENDAR_DAYS = 42; // 6주. 백엔드 조회 기간 한도와 같다

/** "YYYY-MM" ± n개월 */
export function addMonths(month: string, n: number): string {
  const [y, m] = month.split('-').map(Number);
  const total = y * 12 + (m - 1) + n;
  return `${Math.floor(total / 12)}-${String((total % 12) + 1).padStart(2, '0')}`;
}

export const monthOf = (date: string) => date.slice(0, 7);

/** "2030년 1월" */
export function monthLabel(month: string): string {
  const [y, m] = month.split('-').map(Number);
  return `${y}년 ${m}월`;
}

/** 월요일 시작 6주 격자. 1일이 속한 주의 월요일부터 42일 */
export function monthGrid(month: string): string[] {
  const first = weekStartOf(`${month}-01`);
  return Array.from({ length: CALENDAR_DAYS }, (_, i) => addDays(first, i));
}

/**
 * 지난 날의 근태 결과 색. 하루에 여러 근무가 있으면 가장 나쁜 결과를 보여 준다.
 * 결근 > 지각·조퇴·미퇴근 > 일정 외 근무 > 정상
 */
export type DayResult = 'absent' | 'warning' | 'unscheduled' | 'normal';

export function dayResult(items: WorkItem[]): DayResult | null {
  if (items.length === 0) return null;
  if (items.some((i) => i.status === 'ABSENT')) return 'absent';
  if (items.some((i) => i.late || i.earlyLeave || i.status === 'MISSING_CLOCK_OUT')) return 'warning';
  if (items.some((i) => i.unscheduled)) return 'unscheduled';
  if (items.every((i) => i.status === 'COMPLETED')) return 'normal';
  return null; // 아직 근무 중(전날 시작한 야간 근무 등)
}

export const RESULT_LABEL: Record<DayResult, string> = {
  normal: '정상',
  warning: '지각·조퇴',
  absent: '결근',
  unscheduled: '일정 외 근무',
};

/** 날짜별로 묶기 (근무는 시작한 날, 일정 외 근무는 출근한 날) */
export function itemsByDate(items: WorkItem[]): Map<string, WorkItem[]> {
  const map = new Map<string, WorkItem[]>();
  for (const item of items) {
    const date = itemDate(item);
    map.set(date, [...(map.get(date) ?? []), item]);
  }
  return map;
}

/** 이번 달 요약: 실근무 합계(퇴근 완료분), 지각 횟수, 결근 횟수. 격자에 보이는 앞뒤 달 날짜는 제외 */
export function monthSummary(items: WorkItem[], month: string) {
  const inMonth = items.filter((i) => monthOf(itemDate(i)) === month);
  return {
    workMinutes: inMonth.reduce((sum, i) => sum + (i.workMinutes ?? 0), 0),
    late: inMonth.filter((i) => i.late).length,
    absent: inMonth.filter((i) => i.status === 'ABSENT').length,
  };
}
