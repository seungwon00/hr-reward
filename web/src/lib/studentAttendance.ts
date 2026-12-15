import { ApiError } from '@/api/client';
import type { KioskLookup, VisitResult } from '@/api/kiosk';
import type { BoardSession, SessionAttendance, SessionStatus } from '@/api/studentAttendance';

// 학생 출석 화면 공통: 판정 이름·색, 보드 요약, 태블릿 화면 상태

export const SESSION_STATUS_LABEL: Record<SessionStatus, string> = {
  UPCOMING: '수업 전',
  NOT_ARRIVED: '미등원',
  IN_CLASS: '등원',
  PRESENT: '출석',
  LATE: '지각',
  EARLY_LEAVE: '조퇴',
  ABSENT: '결석',
  EXCUSED: '사유 결석',
  PRESENT_OVERRIDE: '출석 인정',
};

export type Tone = 'good' | 'warn' | 'bad' | 'muted';

export const SESSION_STATUS_TONE: Record<SessionStatus, Tone> = {
  UPCOMING: 'muted',
  NOT_ARRIVED: 'warn',
  IN_CLASS: 'good',
  PRESENT: 'good',
  LATE: 'warn',
  EARLY_LEAVE: 'warn',
  ABSENT: 'bad',
  EXCUSED: 'muted',
  PRESENT_OVERRIDE: 'good',
};

export const TONE_CLASS: Record<Tone, string> = {
  good: 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-300',
  warn: 'bg-amber-500/10 text-amber-700 dark:text-amber-300',
  bad: 'bg-destructive/10 text-destructive',
  muted: 'bg-foreground/5 text-muted-foreground',
};

/** 판정 + 함께 붙는 표시 ("지각 · 조퇴", "출석 · 하원 기록 없음") */
export function attendanceLabel(a: SessionAttendance): string {
  const parts = [SESSION_STATUS_LABEL[a.status]];
  if (a.status === 'LATE' && a.earlyLeave) parts.push('조퇴');
  if (a.missingCheckOut) parts.push('하원 기록 없음');
  return parts.join(' · ');
}

const ARRIVED: SessionStatus[] = ['IN_CLASS', 'PRESENT', 'LATE', 'EARLY_LEAVE', 'PRESENT_OVERRIDE'];
const NOT_YET: SessionStatus[] = ['UPCOMING', 'NOT_ARRIVED', 'ABSENT'];

/** 보드의 반 하나 요약: 등원 / 미등원(결석 포함) / 지각 */
export function sessionSummary(session: BoardSession) {
  const statuses = session.students.map((s) => s.attendance);
  return {
    arrived: statuses.filter((a) => ARRIVED.includes(a.status)).length,
    notArrived: statuses.filter((a) => NOT_YET.includes(a.status)).length,
    late: statuses.filter((a) => a.late).length,
  };
}

/** "2027-03-02T15:08:00" → "15:08" */
export const clockOf = (dateTime: string | null) => (dateTime ? dateTime.slice(11, 16) : '');

/** "2027-03" 앞뒤 달 */
export function shiftMonth(month: string, delta: number): string {
  const [y, m] = month.split('-').map(Number);
  const index = y * 12 + (m - 1) + delta;
  return `${Math.floor(index / 12)}-${String((index % 12) + 1).padStart(2, '0')}`;
}

// --- 태블릿 화면 ---

export const PIN_MAX = 6;
export const RESULT_SECONDS = 5;

/** PIN은 4자리 또는 6자리 (설정을 바꿔도 예전 길이 PIN을 계속 쓸 수 있다) */
export const canSubmitPin = (pin: string) => pin.length === 4 || pin.length === 6;

export function pressDigit(pin: string, digit: string): string {
  return pin.length >= PIN_MAX ? pin : pin + digit;
}

export type KioskView =
  | { kind: 'loading' }
  | { kind: 'pairing'; message?: string }
  | { kind: 'keypad'; message?: string }
  | { kind: 'confirm'; lookup: KioskLookup }
  | { kind: 'result'; result: VisitResult }
  | { kind: 'locked' }
  | { kind: 'disconnected' }
  | { kind: 'offline' };

/**
 * 태블릿 API 오류 → 화면. 연결이 끊기면(401) 다시 연결, 잠기면(423) 원장 안내, 서버에 못 닿으면 연결 안내.
 * 그 밖(번호 틀림·시간 지남·방금 등원·잠시 대기)은 키패드에 문구만 띄운다
 */
export function kioskErrorView(error: unknown): KioskView {
  if (!(error instanceof ApiError)) return { kind: 'offline' };
  if (error.status === 0) return { kind: 'offline' };
  if (error.status === 401) return { kind: 'disconnected' };
  if (error.status === 423) return { kind: 'locked' };
  if (error.status === 429) {
    const wait = error.retryAfterSeconds;
    return { kind: 'keypad', message: wait ? `잠시 후 다시 눌러 주세요 (${wait}초)` : '잠시 후 다시 눌러 주세요' };
  }
  return { kind: 'keypad', message: error.message };
}

export const actionLabel = (action: VisitResult['action']) => (action === 'CHECK_IN' ? '등원' : '하원');

/** 결과 화면 인사 */
export const resultGreeting = (result: VisitResult) =>
  result.action === 'CHECK_IN' ? '어서 와요!' : '잘 가요!';

/** 월요일 시작 달력: 주마다 7칸, 그달이 아닌 칸은 null */
export function monthGrid(month: string): (string | null)[][] {
  const [y, m] = month.split('-').map(Number);
  const days = new Date(Date.UTC(y, m, 0)).getUTCDate();
  const firstWeekday = (new Date(Date.UTC(y, m - 1, 1)).getUTCDay() + 6) % 7; // 월 = 0
  const cells: (string | null)[] = Array.from({ length: firstWeekday }, () => null);
  for (let d = 1; d <= days; d++) cells.push(`${month}-${String(d).padStart(2, '0')}`);
  while (cells.length % 7 !== 0) cells.push(null);
  return Array.from({ length: cells.length / 7 }, (_, w) => cells.slice(w * 7, w * 7 + 7));
}
