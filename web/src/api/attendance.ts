import { apiRequest } from '@/api/client';
import type { StoreRole } from '@/api/store';

export type WorkStatus = 'BEFORE_WORK' | 'ABSENT' | 'WORKING' | 'MISSING_CLOCK_OUT' | 'COMPLETED';

export type AttendanceSource = 'PUNCH' | 'MANUAL';
export type CorrectionReason = 'FORGOT_CLOCK_IN' | 'FORGOT_CLOCK_OUT' | 'WRONG_TIME' | 'OTHER';
export type CorrectionRequestType = 'EDIT' | 'ADD';
export type CorrectionRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';
/** APPROVAL_MODE: 매장이 승인 후 반영, MANAGER_REVIEWED: 사장님·매니저가 확인한 기록 */
export type CorrectionPendingReason = 'APPROVAL_MODE' | 'MANAGER_REVIEWED';
export type CorrectionMode = 'IMMEDIATE' | 'APPROVAL';
export type CorrectionAction =
  | 'EDITED' | 'ADDED' | 'REQUESTED' | 'APPROVED' | 'REJECTED' | 'CANCELLED' | 'REVERTED' | 'VOIDED';

/** 근무 항목에 붙는 승인 대기 요청 (기록 수정, 또는 이 일정에 기록 추가) */
export interface PendingCorrection {
  requestId: number;
  type: CorrectionRequestType;
  clockInAt: string;
  clockOutAt: string;
  pendingReason: CorrectionPendingReason;
  requestedAt: string;
}

/**
 * 근무 항목: 일정 1건(출근 여부 무관) 또는 일정 외 출근 1건. 시각은 Asia/Seoul 로컬 시각 문자열.
 * 일정 필드는 일정 외 근무면 null, 출퇴근 필드는 출근 전이면 null.
 * clockInAt·clockOutAt은 반영된 시각이고, 원본(버튼으로 찍은 시각)은 originalClock* (나중에 추가한 기록은 null)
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
  originalClockInAt: string | null;
  originalClockOutAt: string | null;
  source: AttendanceSource | null;
  /** 나중에 추가했거나 반영 시각이 원본과 다르다 ("수정됨") */
  corrected: boolean;
  /** 사장님·매니저가 직접 고친 기록이라 직원 본인의 수정은 승인이 필요하다 */
  managerReviewed: boolean;
  pendingRequest: PendingCorrection | null;
}

export interface AttendanceSettings {
  lateGraceMinutes: number;
  earlyLeaveGraceMinutes: number;
  correctionMode: CorrectionMode;
}

/** 수정·추가 요청 한 건. current*는 지금 반영된 시각, original*은 원본 (추가 요청이면 null) */
export interface CorrectionRequest {
  requestId: number;
  type: CorrectionRequestType;
  status: CorrectionRequestStatus;
  pendingReason: CorrectionPendingReason;
  memberId: number;
  memberName: string;
  attendanceId: number | null;
  scheduleId: number | null;
  scheduledStartAt: string | null;
  scheduledEndAt: string | null;
  currentClockInAt: string | null;
  currentClockOutAt: string | null;
  originalClockInAt: string | null;
  originalClockOutAt: string | null;
  requestedClockInAt: string;
  requestedClockOutAt: string;
  attributedDate: string;
  originalAttributedDate: string;
  reasonCode: CorrectionReason | null;
  reasonText: string | null;
  requestedAt: string;
  decidedAt: string | null;
  decisionNote: string | null;
}

/** 수정·추가 결과. PENDING이면 승인 대기 (pendingReason으로 이유 구분) */
export interface CorrectionResult {
  result: 'APPLIED' | 'PENDING';
  pendingReason: CorrectionPendingReason | null;
  item: WorkItem | null;
  request: CorrectionRequest | null;
}

export interface CorrectionDecision {
  request: CorrectionRequest;
  item: WorkItem | null;
}

export interface RevertResult {
  attendanceId: number;
  /** 나중에 추가한 기록이라 무효 처리됨 */
  voided: boolean;
  item: WorkItem | null;
}

export interface HistoryEntry {
  action: CorrectionAction;
  requestId: number | null;
  actorName: string;
  actorRole: StoreRole;
  correctionMode: CorrectionMode;
  beforeClockInAt: string | null;
  beforeClockOutAt: string | null;
  afterClockInAt: string | null;
  afterClockOutAt: string | null;
  reasonCode: CorrectionReason | null;
  reasonText: string | null;
  occurredAt: string;
}

export interface RecordHistory {
  attendanceId: number;
  memberId: number;
  memberName: string;
  source: AttendanceSource;
  originalClockInAt: string | null;
  originalClockOutAt: string | null;
  clockInAt: string;
  clockOutAt: string | null;
  corrected: boolean;
  managerReviewed: boolean;
  voided: boolean;
  histories: HistoryEntry[];
}

export interface CorrectionInput {
  clockInAt: string;
  clockOutAt: string;
  reasonCode: CorrectionReason | null;
  reasonText: string | null;
}

export interface RecordAddInput extends CorrectionInput {
  /** 빼면 본인 */
  memberId?: number;
  /** 빼면 일정 외 근무 */
  scheduleId?: number;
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

// 출퇴근 기록 수정. 직원·매니저 본인 기록은 매장 설정·관리자 확인 여부에 따라 승인 요청이 될 수 있다

export const correctRecord = (storeId: number, attendanceId: number, input: CorrectionInput) =>
  apiRequest<CorrectionResult>(`${attendancesPath(storeId)}/records/${attendanceId}`, { method: 'PATCH', body: input });

export const addRecord = (storeId: number, input: RecordAddInput) =>
  apiRequest<CorrectionResult>(`${attendancesPath(storeId)}/records`, { method: 'POST', body: input });

export const getRecordHistory = (storeId: number, attendanceId: number) =>
  apiRequest<RecordHistory>(`${attendancesPath(storeId)}/records/${attendanceId}/history`);

export const revertRecord = (storeId: number, attendanceId: number) =>
  apiRequest<RevertResult>(`${attendancesPath(storeId)}/records/${attendanceId}/revert`, { method: 'POST' });

export const getMyCorrectionRequests = (storeId: number, from: string, to: string) =>
  apiRequest<CorrectionRequest[]>(`${attendancesPath(storeId)}/me/correction-requests?from=${from}&to=${to}`);

export const cancelCorrectionRequest = (storeId: number, requestId: number) =>
  apiRequest<CorrectionDecision>(`${attendancesPath(storeId)}/me/correction-requests/${requestId}/cancel`,
    { method: 'POST' });

export const getPendingCorrections = (storeId: number) =>
  apiRequest<{ count: number; requests: CorrectionRequest[] }>(`${attendancesPath(storeId)}/correction-requests`);

export const approveCorrection = (storeId: number, requestId: number) =>
  apiRequest<CorrectionDecision>(`${attendancesPath(storeId)}/correction-requests/${requestId}/approve`,
    { method: 'POST' });

export const rejectCorrection = (storeId: number, requestId: number, note: string | null) =>
  apiRequest<CorrectionDecision>(`${attendancesPath(storeId)}/correction-requests/${requestId}/reject`,
    { method: 'POST', body: { note } });
