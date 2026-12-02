import { apiRequest } from '@/api/client';

// 시각은 모두 Asia/Seoul 로컬 시각 문자열 (예: 2030-01-07T22:00:00)
export interface Schedule {
  scheduleId: number;
  memberId: number;
  memberName: string;
  startAt: string;
  endAt: string;
}

export interface ScheduleCopyResult {
  createdCount: number;
  /** 퇴사 직원의 일정, 이번 주 기존 근무와 겹친 일정 */
  skippedCount: number;
}

const schedulesPath = (storeId: number) => `/api/v1/stores/${storeId}/schedules`;
const period = (from: string, to: string) => `?from=${from}&to=${to}`;

export const getSchedules = (storeId: number, from: string, to: string) =>
  apiRequest<Schedule[]>(`${schedulesPath(storeId)}${period(from, to)}`);

export const getMySchedules = (storeId: number, from: string, to: string) =>
  apiRequest<Schedule[]>(`${schedulesPath(storeId)}/me${period(from, to)}`);

export const createSchedule = (storeId: number, memberId: number, startAt: string, endAt: string) =>
  apiRequest<Schedule>(schedulesPath(storeId), { method: 'POST', body: { memberId, startAt, endAt } });

export const updateSchedule = (storeId: number, scheduleId: number, startAt: string, endAt: string) =>
  apiRequest<Schedule>(`${schedulesPath(storeId)}/${scheduleId}`, { method: 'PUT', body: { startAt, endAt } });

export const deleteSchedule = (storeId: number, scheduleId: number) =>
  apiRequest<void>(`${schedulesPath(storeId)}/${scheduleId}`, { method: 'DELETE' });

export const copyPreviousWeek = (storeId: number, weekStart: string) =>
  apiRequest<ScheduleCopyResult>(`${schedulesPath(storeId)}/copy-previous-week`, {
    method: 'POST', body: { weekStart },
  });
