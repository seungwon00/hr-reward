import type { WorkItem, WorkStatus } from '@/api/attendance';
import { addDays, monthDayLabel, shiftLabel } from '@/lib/schedule';

// 출퇴근 화면 계산. 시각은 서버와 같은 Asia/Seoul 로컬 시각 문자열로만 비교한다

const SEOUL_DATE_TIME = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
});

/** 서울 기준 현재 시각 "YYYY-MM-DDTHH:mm:ss" */
export function seoulNow(now: Date = new Date()): string {
  const parts = Object.fromEntries(SEOUL_DATE_TIME.formatToParts(now).map((p) => [p.type, p.value]));
  return `${parts.year}-${parts.month}-${parts.day}T${parts.hour}:${parts.minute}:${parts.second}`;
}

/** "HH:mm" */
export const clockTime = (dateTime: string) => dateTime.slice(11, 16);

export const STATUS_LABEL: Record<WorkStatus, string> = {
  BEFORE_WORK: '출근 전',
  ABSENT: '결근',
  WORKING: '근무 중',
  MISSING_CLOCK_OUT: '미퇴근',
  COMPLETED: '퇴근 완료',
};

// 서버와 같은 규칙: 일정 시작 60분 전부터 종료 전까지 출근하면 그 일정에 연결된다
const CLOCK_IN_EARLY_MINUTES = 60;

const minusMinutes = (dateTime: string, minutes: number) => {
  const d = new Date(`${dateTime}Z`);
  d.setUTCMinutes(d.getUTCMinutes() - minutes);
  return d.toISOString().slice(0, 19);
};

export type TodayCard =
  | { kind: 'working'; item: WorkItem }
  | { kind: 'before'; next: WorkItem | null }
  | { kind: 'done'; last: WorkItem };

/**
 * 근무 화면의 오늘 카드 상태.
 * - 근무 중인 기록이 있으면 working (퇴근 버튼)
 * - 아직 출근 안 한 오늘 일정이 있으면 before (가장 이른 일정)
 * - 오늘 퇴근까지 마쳤으면 done
 * - 그 외(일정 없음, 결근만 남음)는 before + next 없음
 */
export function todayCard(items: WorkItem[]): TodayCard {
  const working = items.find((i) => i.status === 'WORKING');
  if (working) return { kind: 'working', item: working };
  const next = items.find((i) => i.status === 'BEFORE_WORK');
  if (next) return { kind: 'before', next };
  const completed = items.filter((i) => i.status === 'COMPLETED');
  if (completed.length > 0) return { kind: 'done', last: completed[completed.length - 1] };
  return { kind: 'before', next: null };
}

/**
 * 근무 중이 아닐 때의 출근 버튼.
 * - primary: 오늘 아직 출근하지 않은 일정이 남아 있음 (분할 근무의 다음 일정 포함) → 큰 "출근하기"
 * - unscheduled: 퇴근을 마쳤거나 오늘 남은 일정이 없음 → 작은 보조 버튼 "일정 외 근무 시작"(확인 후)
 */
export function clockInButton(card: TodayCard): 'primary' | 'unscheduled' | null {
  if (card.kind === 'working') return null;
  return card.kind === 'before' && card.next !== null ? 'primary' : 'unscheduled';
}

/** 지금 출근하면 일정에 연결되는지 (아니면 "일정 외 근무" 확인을 받는다) */
export const willLinkSchedule = (items: WorkItem[], now: string) =>
  items.some((i) => i.status === 'BEFORE_WORK' && i.scheduledStartAt !== null && i.scheduledEndAt !== null
    && minusMinutes(i.scheduledStartAt, CLOCK_IN_EARLY_MINUTES) <= now && now < i.scheduledEndAt);

/** 퇴근을 누르지 않아 미퇴근으로 남은 기록 */
export const missedClockOuts = (items: WorkItem[]) => items.filter((i) => i.status === 'MISSING_CLOCK_OUT');

/**
 * 오늘 카드 아래 목록에 보일 근무. 미퇴근은 안내 문구로 따로 보여 주므로 빼고,
 * 남은 근무가 둘 이상(분할 근무 등)일 때만 목록을 보인다 (하나면 카드 내용과 같아서 숨김)
 */
export function todayListItems(items: WorkItem[]): WorkItem[] {
  const listed = items.filter((i) => i.status !== 'MISSING_CLOCK_OUT');
  return listed.length > 1 ? listed : [];
}

export type TodayGroupKey = 'WORKING' | 'BEFORE_WORK' | 'SCHEDULED' | 'MISSING_CLOCK_OUT' | 'ABSENT' | 'COMPLETED';

/** 관리자 오늘 현황 묶음. 미출근(BEFORE_WORK)은 시작 시각이 지났는데 출근 기록이 없는 사람만, 시작 전이면 예정 */
export const TODAY_GROUPS: { key: TodayGroupKey; label: string }[] = [
  { key: 'WORKING', label: '근무 중' },
  { key: 'BEFORE_WORK', label: '미출근' },
  { key: 'SCHEDULED', label: '예정' },
  { key: 'MISSING_CLOCK_OUT', label: '미퇴근' },
  { key: 'ABSENT', label: '결근' },
  { key: 'COMPLETED', label: '퇴근 완료' },
];

/** 미출근: 출근 전인데 일정 시작 시각이 지났다 (시작 전이면 예정) */
export const isPastStart = (item: WorkItem, now: string) =>
  item.status === 'BEFORE_WORK' && item.scheduledStartAt !== null && item.scheduledStartAt < now;

/**
 * 관리자 오늘 현황: 상태별로 묶는다 (그룹 안 순서는 서버 정렬 유지).
 * 출근 전 일정은 now 기준으로 미출근(시작 시각 지남)과 예정(시작 전)으로 나눈다.
 * 출퇴근 화면 오늘 탭과 매장 "오늘" 요약이 같은 함수를 써서 숫자가 같다
 */
export function groupByStatus(items: WorkItem[], now: string): Record<TodayGroupKey, WorkItem[]> {
  const groups: Record<TodayGroupKey, WorkItem[]> = {
    WORKING: [], BEFORE_WORK: [], SCHEDULED: [], MISSING_CLOCK_OUT: [], ABSENT: [], COMPLETED: [],
  };
  for (const item of items) {
    groups[item.status === 'BEFORE_WORK' && !isPastStart(item, now) ? 'SCHEDULED' : item.status].push(item);
  }
  return groups;
}

/** 근무 항목이 속한 날짜: 일정 시작일, 일정 외 근무면 출근일 */
export const itemDate = (item: WorkItem) => (item.scheduledStartAt ?? item.clockInAt ?? '').slice(0, 10);

/**
 * 오늘 근무 일정(Asia/Seoul, now 기준): 오늘 시작한 일정 + 어제 시작해서 아직 끝나지 않은 일정(자정을 넘긴 야간 근무).
 * 서버의 오늘 목록과 같은 규칙. 일정의 소속 날짜(근무 기록·마감·급여)는 그대로 시작일이다
 */
export function isTodayShift(item: WorkItem, now: string): boolean {
  const today = now.slice(0, 10);
  const date = itemDate(item);
  if (date === today) return true;
  return date === addDays(today, -1) && item.scheduledEndAt !== null && item.scheduledEndAt > now;
}

/**
 * 오늘 화면에 보일 근무: 오늘 근무 일정(isTodayShift) + 열린 기록(근무 중, 퇴근 가능 시간이 지난 미퇴근).
 * 서버는 열린 기록을 날짜와 관계없이 모두 보내므로(미퇴근 안내용) 그대로 두고, 끝난 어제 일정만 뺀다.
 * 화면을 연 채 자정을 넘겨도 끝난 어제 근무가 오늘에 섞이지 않는다
 */
export const todayItems = (items: WorkItem[], now: string) => items.filter((i) =>
  isTodayShift(i, now) || i.status === 'WORKING' || i.status === 'MISSING_CLOCK_OUT');

/** 오늘 "출근" 숫자에 들어가는 근무: 근무 중이거나 오늘 근무 일정. 오래된 미퇴근은 목록(미퇴근 묶음)에만 */
const countsToday = (item: WorkItem, now: string) => item.status === 'WORKING' || isTodayShift(item, now);

/**
 * 오늘 목록의 근무 시간. 시작일이 오늘이 아니면 날짜를 붙인다: "12/23 23:48 ~ 익일 04:48" (근무 기록 표와 같은 형식).
 * 일정 외 근무면 null
 */
export function todayShiftLabel(item: WorkItem, now: string): string | null {
  if (!item.scheduledStartAt || !item.scheduledEndAt) return null;
  const label = shiftLabel(item.scheduledStartAt, item.scheduledEndAt);
  const date = itemDate(item);
  return date === now.slice(0, 10) ? label : `${monthDayLabel(date)} ${label}`;
}

export interface TodaySummary {
  /** 출근한 사람(근무 중·미퇴근·퇴근 완료). 오늘 근무 일정이 아닌 오래된 미퇴근은 세지 않는다 */
  clockedIn: number;
  late: number;
  /** 미출근: 시작 시각이 지났는데 출근 기록이 없음. 결근은 세지 않는다 */
  noShow: number;
}

/** 매장 "오늘" 요약 숫자 (오늘 근무, groupByStatus와 같은 묶음) */
export function todaySummary(items: WorkItem[], now: string): TodaySummary {
  const counted = todayItems(items, now).filter((i) => countsToday(i, now));
  const groups = groupByStatus(counted, now);
  return {
    clockedIn: groups.WORKING.length + groups.MISSING_CLOCK_OUT.length + groups.COMPLETED.length,
    late: counted.filter((i) => i.late).length,
    noShow: groups.BEFORE_WORK.length,
  };
}
