import type { WorkItem } from '@/api/attendance';
import { itemDate } from '@/lib/attendance';
import { addDays, weekStartOf } from '@/lib/schedule';

// 월간 달력 계산. 날짜는 서울 기준 "YYYY-MM-DD", 월은 "YYYY-MM" 문자열로만 다룬다

export const CALENDAR_DAYS = 42; // 최대 6주. 백엔드 조회 기간 한도와 같다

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

const daysInMonth = (month: string) => {
  const [y, m] = month.split('-').map(Number);
  return new Date(Date.UTC(y, m, 0)).getUTCDate();
};

/**
 * 월요일 시작 격자. 1일이 속한 주의 월요일부터 그 달에 필요한 주 수(4~6주)만큼.
 * 마지막 줄이 전부 다음 달이면 그 줄은 만들지 않는다
 */
export function monthGrid(month: string): string[] {
  const first = weekStartOf(`${month}-01`);
  const leading = (new Date(`${month}-01T00:00:00Z`).getUTCDay() + 6) % 7; // 1일 앞의 지난달 칸 수 (월=0)
  const weeks = Math.ceil((leading + daysInMonth(month)) / 7);
  return Array.from({ length: Math.min(weeks * 7, CALENDAR_DAYS) }, (_, i) => addDays(first, i));
}

/** 근무 결과 색: 결근 빨강, 지각·조퇴·미퇴근 주황, 일정 외 근무 파랑, 정상 초록 */
export type DayResult = 'absent' | 'warning' | 'unscheduled' | 'normal';

/**
 * 근무 항목 하나의 달력 표시.
 * - 출퇴근 기록이 있으면 날짜와 상관없이 결과 색 (근무 중이면 지금까지의 결과: 지각이면 주황, 아니면 정상)
 * - 기록이 없으면 일정 종료 전은 예정(scheduled, 보라 칩), 종료 후는 결근 — 서버 상태 BEFORE_WORK / ABSENT 그대로
 */
export function itemResult(item: WorkItem): DayResult | 'scheduled' {
  if (item.status === 'BEFORE_WORK') return 'scheduled';
  if (item.status === 'ABSENT') return 'absent';
  if (item.late || item.earlyLeave || item.status === 'MISSING_CLOCK_OUT') return 'warning';
  if (item.unscheduled) return 'unscheduled';
  return 'normal';
}

const SEVERITY: DayResult[] = ['absent', 'warning', 'unscheduled', 'normal'];

/**
 * 날짜 칸 색: 결과가 있는 항목 중 가장 나쁜 결과 (결근 > 지각·조퇴·미퇴근 > 일정 외 > 정상).
 * 예정 항목만 있으면 null (칸은 칩으로 표시)
 */
export function dayResult(items: WorkItem[]): DayResult | null {
  const results = items.map(itemResult).filter((r): r is DayResult => r !== 'scheduled');
  return SEVERITY.find((r) => results.includes(r)) ?? null;
}

/** 칩으로 보일 예정 근무 (출근 전이고 아직 일정 종료 전) */
export const scheduledItems = (items: WorkItem[]) => items.filter((i) => itemResult(i) === 'scheduled');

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

/** 이번 달 요약: 실근무 합계(퇴근 완료분), 지각·조퇴·결근 횟수. 격자에 보이는 앞뒤 달 날짜는 제외 */
export function monthSummary(items: WorkItem[], month: string) {
  const inMonth = items.filter((i) => monthOf(itemDate(i)) === month);
  return {
    workMinutes: inMonth.reduce((sum, i) => sum + (i.workMinutes ?? 0), 0),
    late: inMonth.filter((i) => i.late).length,
    earlyLeave: inMonth.filter((i) => i.earlyLeave).length,
    absent: inMonth.filter((i) => i.status === 'ABSENT').length,
  };
}
