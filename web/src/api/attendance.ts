import { apiRequest } from '@/api/client';

export type WorkStatus = 'BEFORE_WORK' | 'ABSENT' | 'WORKING' | 'MISSING_CLOCK_OUT' | 'COMPLETED';

/**
 * 근무 항목: 일정 1건(출근 여부 무관) 또는 일정 외 출근 1건. 시각은 Asia/Seoul 로컬 시각 문자열.
 * 일정 필드는 일정 외 근무면 null, 출퇴근 필드는 출근 전이면 null
 */
export interface WorkItem {
  scheduleId: number | null;
  attendanceId: number | null;
  memberId: number;
  memberName: string;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  breakMinutes: number | null;
  clockInAt: string | null;
  clockOutAt: string | null;
  status: WorkStatus;
  late: boolean;
  earlyLeave: boolean;
  unscheduled: boolean;
  /** 실근무 시간(분). 퇴근 완료일 때만 값이 있다 */
  workMinutes: number | null;
}

export interface AttendanceSettings {
  lateGraceMinutes: number;
  earlyLeaveGraceMinutes: number;
}

const attendancesPath = (storeId: number) => `/api/v1/stores/${storeId}/attendances`;
const settingsPath = (storeId: number) => `/api/v1/stores/${storeId}/attendance-settings`;

export const clockIn = (storeId: number) =>
  apiRequest<WorkItem>(`${attendancesPath(storeId)}/clock-in`, { method: 'POST' });

export const clockOut = (storeId: number) =>
  apiRequest<WorkItem>(`${attendancesPath(storeId)}/clock-out`, { method: 'POST' });

export const getMyToday = (storeId: number) => apiRequest<WorkItem[]>(`${attendancesPath(storeId)}/me/today`);

export const getMyRecords = (storeId: number, from: string, to: string) =>
  apiRequest<WorkItem[]>(`${attendancesPath(storeId)}/me?from=${from}&to=${to}`);

export const getStoreToday = (storeId: number) => apiRequest<WorkItem[]>(`${attendancesPath(storeId)}/today`);

export const getStoreRecords = (storeId: number, from: string, to: string, memberId?: number) =>
  apiRequest<WorkItem[]>(
    `${attendancesPath(storeId)}?from=${from}&to=${to}${memberId ? `&memberId=${memberId}` : ''}`,
  );

export const getAttendanceSettings = (storeId: number) => apiRequest<AttendanceSettings>(settingsPath(storeId));

export const changeAttendanceSettings = (storeId: number, settings: AttendanceSettings) =>
  apiRequest<AttendanceSettings>(settingsPath(storeId), { method: 'PATCH', body: settings });
