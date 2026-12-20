import { apiRequest } from '@/api/client';
import type { Grade } from '@/api/academy';

// 학생 출석: 오늘 출석 보드, 학생 달력, 방문 추가·수정·무효, 사유 결석·출석 인정 (학원만)

export type SessionStatus =
  | 'UPCOMING' | 'NOT_ARRIVED' | 'IN_CLASS' | 'PRESENT' | 'LATE' | 'EARLY_LEAVE' | 'ABSENT'
  | 'EXCUSED' | 'PRESENT_OVERRIDE';

export type SessionMarkType = 'EXCUSED' | 'PRESENT_OVERRIDE';

export interface SessionAttendance {
  status: SessionStatus;
  late: boolean;
  earlyLeave: boolean;
  /** 하원 기록 없음 (등원한 날 23:59까지 하원하지 않음) */
  missingCheckOut: boolean;
  checkInAt: string | null;
  checkOutAt: string | null;
  markId: number | null;
  markType: SessionMarkType | null;
  markMemo: string | null;
}

export type PresenceState = 'IN_ACADEMY' | 'LEFT' | 'NOT_YET';

/** 수업과 상관없이 그날 방문 기준 지금 상태 */
export interface DayPresence {
  state: PresenceState;
  /** IN_ACADEMY: 지금 방문의 등원 시각 */
  checkInAt: string | null;
  /** LEFT: 마지막 하원 시각 (하원 기록 없이 닫혔으면 null) */
  checkOutAt: string | null;
}

export interface BoardStudent {
  studentId: number;
  name: string;
  grade: Grade;
  /** 소속 반 (없으면 null). 강사도 받는 응답이라 생년월일은 없다 */
  groupId: number | null;
  groupName: string | null;
  presence: DayPresence;
  /** 이 수업의 판정 */
  attendance: SessionAttendance;
}

export interface BoardSession {
  scheduleId: number;
  classId: number;
  className: string;
  teacherName: string | null;
  startTime: string;
  endTime: string;
  students: BoardStudent[];
}

export interface TodayBoard {
  date: string;
  sessions: BoardSession[];
}

export interface StudentVisit {
  visitId: number;
  studentId: number;
  /** 원본 (태블릿이 찍은 시각) */
  checkInAt: string;
  checkOutAt: string | null;
  /** 판정에 쓰는 시각 (원장 수정 반영) */
  effectiveCheckInAt: string;
  effectiveCheckOutAt: string | null;
  source: 'KIOSK' | 'MANUAL';
  open: boolean;
  missedCheckOut: boolean;
  corrected: boolean;
  voided: boolean;
}

export interface CalendarSession {
  date: string;
  scheduleId: number;
  classId: number;
  className: string;
  startTime: string;
  endTime: string;
  attendance: SessionAttendance;
}

export interface StudentMonth {
  studentId: number;
  name: string;
  month: string;
  sessions: CalendarSession[];
  /** 원장·실장만 (강사는 null) */
  visits: StudentVisit[] | null;
  holidays: { date: string; classId: number | null; className: string | null; reason: string | null }[];
}

const base = (storeId: number) => `/api/v1/stores/${storeId}`;

export const getTodayBoard = (storeId: number, date?: string) =>
  apiRequest<TodayBoard>(`${base(storeId)}/student-attendance/today${date ? `?date=${date}` : ''}`);

export const getStudentMonth = (storeId: number, studentId: number, month: string) =>
  apiRequest<StudentMonth>(`${base(storeId)}/students/${studentId}/attendance?month=${month}`);

export const addStudentVisit = (storeId: number, body: { studentId: number; checkInAt: string; checkOutAt: string }) =>
  apiRequest<StudentVisit>(`${base(storeId)}/student-visits`, { method: 'POST', body });

export const correctStudentVisit = (storeId: number, visitId: number,
  body: { checkInAt: string; checkOutAt: string | null }) =>
  apiRequest<StudentVisit>(`${base(storeId)}/student-visits/${visitId}`, { method: 'PATCH', body });

export const voidStudentVisit = (storeId: number, visitId: number) =>
  apiRequest<StudentVisit>(`${base(storeId)}/student-visits/${visitId}/void`, { method: 'POST' });

export const markSession = (storeId: number, body: {
  studentId: number; scheduleId: number; date: string; type: SessionMarkType; memo?: string | null;
}) => apiRequest<{ markId: number }>(`${base(storeId)}/student-session-marks`, { method: 'PUT', body });

export const unmarkSession = (storeId: number, markId: number) =>
  apiRequest<void>(`${base(storeId)}/student-session-marks/${markId}`, { method: 'DELETE' });
