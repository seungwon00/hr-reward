import { ApiError } from '@/api/client';
import type { KioskLookup, VisitResult } from '@/api/kiosk';
import type { BoardSession, DayPresence, SessionAttendance, SessionStatus } from '@/api/studentAttendance';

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
export function attendanceLabel(a: Pick<SessionAttendance, 'status' | 'earlyLeave' | 'missingCheckOut'>): string {
  const parts = [SESSION_STATUS_LABEL[a.status]];
  if (a.status === 'LATE' && a.earlyLeave) parts.push('조퇴');
  if (a.missingCheckOut) parts.push('하원 기록 없음');
  return parts.join(' · ');
}

/**
 * 보드의 반 하나 요약.
 * 등원 = 오늘 방문이 있는 학생, 아직 안 옴 = 오늘 방문이 없는 학생 (수업과 상관없이),
 * 미등원 = 수업이 시작됐는데 이 수업에 연결된 방문이 없는 학생(NOT_ARRIVED), 지각 = 이 수업 지각
 */
export function sessionSummary(session: BoardSession) {
  return {
    arrived: session.students.filter((s) => s.presence.state !== 'NOT_YET').length,
    notYet: session.students.filter((s) => s.presence.state === 'NOT_YET').length,
    notArrived: session.students.filter((s) => s.attendance.status === 'NOT_ARRIVED').length,
    late: session.students.filter((s) => s.attendance.late).length,
    absent: session.students.filter((s) => s.attendance.status === 'ABSENT').length,
  };
}

/** 수업에 제시간에 온 판정 (지각은 따로 센다) */
const ON_TIME: SessionStatus[] = ['IN_CLASS', 'PRESENT', 'PRESENT_OVERRIDE', 'EARLY_LEAVE'];

/**
 * 오늘 출석 화면 위쪽 숫자. 기준이 둘이다.
 * - 학원 기준(태블릿 방문): 등원 = 오늘 학원에 온 학생, 오늘 안 옴 = 오늘 방문이 없는 학생
 * - 수업 결과 기준: 출석·지각·결석·아직 안 옴(수업이 시작됐는데 이 수업에 오지 않음 = NOT_ARRIVED)
 * 그래서 수업이 끝난 뒤 등원한 학생은 등원 1 + 결석 1로 보인다.
 * 학생 한 명은 한 칸에 한 번만 센다(두 수업을 들어도). 수업 결과는 어느 수업에서든 그랬으면 센다
 */
export function boardSummary(sessions: BoardSession[]) {
  const byStudent = new Map<number, BoardSession['students'][number][]>();
  for (const session of sessions) {
    for (const s of session.students) byStudent.set(s.studentId, [...(byStudent.get(s.studentId) ?? []), s]);
  }
  const rows = [...byStudent.values()];
  return {
    arrived: rows.filter((r) => r[0].presence.state !== 'NOT_YET').length,
    notYet: rows.filter((r) => r[0].presence.state === 'NOT_YET').length,
    present: rows.filter((r) => r.some((s) => ON_TIME.includes(s.attendance.status) && !s.attendance.late)).length,
    late: rows.filter((r) => r.some((s) => s.attendance.late)).length,
    absent: rows.filter((r) => r.some((s) => s.attendance.status === 'ABSENT')).length,
    notArrived: rows.filter((r) => r.some((s) => s.attendance.status === 'NOT_ARRIVED')).length,
  };
}

/** 지금 상태: "학원에 있음 00:07" / "하원함 17:05" / "아직 안 옴" */
export function presenceLabel(p: DayPresence): string {
  if (p.state === 'IN_ACADEMY') return `학원에 있음 ${clockOf(p.checkInAt)}`;
  if (p.state === 'LEFT') return p.checkOutAt ? `하원함 ${clockOf(p.checkOutAt)}` : '하원함 (하원 기록 없음)';
  return '아직 안 옴';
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
  | { kind: 'keypad'; message?: string; tone?: 'error' | 'info' }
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
    return { kind: 'keypad', message: wait ? `잠시 후 다시 눌러 주세요 (${wait}초)` : '잠시 후 다시 눌러 주세요', tone: 'error' };
  }
  // "방금 등원했어요"는 잘못이 아니라 안내
  return { kind: 'keypad', message: error.message, tone: error.code === 'D007' ? 'info' : 'error' };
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

/** 보드에 나오는 소속 반 (이름 순, 중복 없이). 소속 반이 없는 학생은 넣지 않는다 */
export function boardGroups(sessions: BoardSession[]): { groupId: number; name: string }[] {
  const byId = new Map<number, string>();
  for (const s of sessions.flatMap((session) => session.students)) {
    if (s.groupId !== null && s.groupName !== null) byId.set(s.groupId, s.groupName);
  }
  return [...byId.entries()].map(([groupId, name]) => ({ groupId, name })).sort((a, b) => a.name.localeCompare(b.name, 'ko'));
}

/** 소속 반으로 거른 보드: 그 반 학생만 남기고, 남는 학생이 없는 수업은 뺀다. null이면 그대로 */
export function filterBoardByGroup(sessions: BoardSession[], groupId: number | null): BoardSession[] {
  if (groupId === null) return sessions;
  return sessions
    .map((session) => ({ ...session, students: session.students.filter((s) => s.groupId === groupId) }))
    .filter((session) => session.students.length > 0);
}
