import { apiRequest } from '@/api/client';
import type { ScheduleSwap } from '@/api/swap';

// 시각은 모두 Asia/Seoul 로컬 시각 문자열 (예: 2030-01-07T22:00:00)
export interface Schedule {
  scheduleId: number;
  memberId: number;
  memberName: string;
  startAt: string;
  endAt: string;
  /** 휴게시간(분) */
  breakMinutes: number;
  /** 실근무 시간(분) = 근무 길이 - 휴게시간 */
  workMinutes: number;
  /** 대타 구하는 중(OPEN)이거나 대타로 받은(TAKEN) 근무면 그 요청, 아니면 null */
  swap: ScheduleSwap | null;
}

export interface ScheduleInput {
  startAt: string;
  endAt: string;
  breakMinutes: number;
}

export interface ScheduleCopyResult {
  createdCount: number;
  /** 퇴사 직원의 일정, 이번 주 기존 근무와 겹친 일정 */
  skippedCount: number;
}

/** 연간 달력: 날짜별 근무 합계 (근무 시작일 기준, 근무 없는 날은 빠진다) */
export interface ScheduleYearDay {
  date: string;
  shiftCount: number;
  memberCount: number;
  /** 실근무 시간(분, 휴게 제외) */
  minutes: number;
}

export interface ScheduleYearSummary {
  year: number;
  /** 매장을 만든 해. 연간 달력 ◀의 끝 */
  storeFirstYear: number;
  days: ScheduleYearDay[];
  /** 근태가 마감된 달 (1~12) */
  closedMonths: number[];
}

const schedulesPath = (storeId: number) => `/api/v1/stores/${storeId}/schedules`;
const period = (from: string, to: string) => `?from=${from}&to=${to}`;

export const getSchedules = (storeId: number, from: string, to: string) =>
  apiRequest<Schedule[]>(`${schedulesPath(storeId)}${period(from, to)}`);

export const getMySchedules = (storeId: number, from: string, to: string) =>
  apiRequest<Schedule[]>(`${schedulesPath(storeId)}/me${period(from, to)}`);

/** 사장님·매니저: 매장 전체 또는 memberId 한 명. 직원은 본인만 */
export const getScheduleYearSummary = (storeId: number, year: number, memberId?: number | null) =>
  apiRequest<ScheduleYearSummary>(`${schedulesPath(storeId)}/year-summary?year=${year}${memberId ? `&memberId=${memberId}` : ''}`);

/** 역할과 관계없이 본인 근무만 (내 근무) */
export const getMyScheduleYearSummary = (storeId: number, year: number) =>
  apiRequest<ScheduleYearSummary>(`${schedulesPath(storeId)}/year-summary/me?year=${year}`);

export const createSchedule = (storeId: number, memberId: number, input: ScheduleInput) =>
  apiRequest<Schedule>(schedulesPath(storeId), { method: 'POST', body: { memberId, ...input } });

export const updateSchedule = (storeId: number, scheduleId: number, input: ScheduleInput) =>
  apiRequest<Schedule>(`${schedulesPath(storeId)}/${scheduleId}`, { method: 'PUT', body: input });

export const deleteSchedule = (storeId: number, scheduleId: number) =>
  apiRequest<void>(`${schedulesPath(storeId)}/${scheduleId}`, { method: 'DELETE' });

export const copyPreviousWeek = (storeId: number, weekStart: string) =>
  apiRequest<ScheduleCopyResult>(`${schedulesPath(storeId)}/copy-previous-week`, {
    method: 'POST', body: { weekStart },
  });
