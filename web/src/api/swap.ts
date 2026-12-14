import { apiRequest } from '@/api/client';

// 대타 구하기. 시각은 모두 Asia/Seoul 로컬 시각 문자열

/** 시작 시각이 지난 OPEN은 서버가 EXPIRED로 보여 준다 */
export type SwapStatus = 'OPEN' | 'TAKEN' | 'CANCELLED' | 'EXPIRED' | 'REVERTED';

/** USER만 사람이 취소한 것이고, 나머지는 일정 변경에 따른 자동 취소 */
export type SwapCancelReason = 'USER' | 'SCHEDULE_CHANGED' | 'SCHEDULE_DELETED' | 'MEMBER_LEFT';

/** 받을 수 없는 이유: 내 근무 / 그 시간에 내 다른 근무가 있음 */
export type SwapBlockReason = 'OWN_SHIFT' | 'OVERLAP';

/** 받을 수 있는 대타 목록 한 건. 배지 숫자는 takeable 건수 */
export interface OpenSwap {
  swapId: number;
  scheduleId: number;
  shiftStartAt: string;
  shiftEndAt: string;
  shiftBreakMinutes: number;
  workMinutes: number;
  originalMemberId: number;
  originalMemberName: string;
  requestedAt: string;
  takeable: boolean;
  blockReason: SwapBlockReason | null;
}

/** 대타 요청과 이력. scheduleId는 일정이 삭제됐으면 null, cancelledByName이 null이면 자동 취소 */
export interface Swap {
  swapId: number;
  scheduleId: number | null;
  shiftStartAt: string;
  shiftEndAt: string;
  shiftBreakMinutes: number;
  workMinutes: number;
  status: SwapStatus;
  originalMemberId: number;
  originalMemberName: string;
  takerMemberId: number | null;
  takerMemberName: string | null;
  requestedByName: string | null;
  requestedAt: string;
  takenAt: string | null;
  cancelledByName: string | null;
  cancelledAt: string | null;
  cancelReason: SwapCancelReason | null;
  revertedByName: string | null;
  revertedAt: string | null;
  expiredAt: string | null;
}

export type TakeWarning = 'NEW_WEEKLY_HOLIDAY' | 'OVER_52_HOURS';

/** 받기 전 확인: 받는 사람의 그 주(월~일) 이 매장 일정 합계(분). 경고만 하고 막지는 않는다 */
export interface TakePreview {
  swapId: number;
  weekStart: string;
  weekMinutesBefore: number;
  weekMinutesAfter: number;
  warnings: TakeWarning[];
}

/** 근무표·내 근무에 붙는 대타 표시. OPEN: 대타 구하는 중, TAKEN: 대타로 받은 근무 */
export interface ScheduleSwap {
  swapId: number;
  status: 'OPEN' | 'TAKEN';
  originalMemberId: number;
  originalMemberName: string;
}

const storePath = (storeId: number) => `/api/v1/stores/${storeId}`;
const swapPath = (storeId: number, swapId: number) => `${storePath(storeId)}/swap-requests/${swapId}`;
const period = (from: string, to: string) => `?from=${from}&to=${to}`;

/** 대타 올리기. 직원은 본인 근무만, 관리자는 아무 직원 근무나 (대신 올리기) */
export const openSwap = (storeId: number, scheduleId: number) =>
  apiRequest<Swap>(`${storePath(storeId)}/schedules/${scheduleId}/swap-requests`, { method: 'POST' });

export const getOpenSwaps = (storeId: number) => apiRequest<OpenSwap[]>(`${storePath(storeId)}/swap-requests/open`);

export const getTakePreview = (storeId: number, swapId: number) =>
  apiRequest<TakePreview>(`${swapPath(storeId, swapId)}/take-preview`);

export const takeSwap = (storeId: number, swapId: number) =>
  apiRequest<Swap>(`${swapPath(storeId, swapId)}/take`, { method: 'POST' });

export const cancelSwap = (storeId: number, swapId: number) =>
  apiRequest<Swap>(`${swapPath(storeId, swapId)}/cancel`, { method: 'POST' });

/** 원래 담당자로 되돌리기 (관리자) */
export const revertSwap = (storeId: number, swapId: number) =>
  apiRequest<Swap>(`${swapPath(storeId, swapId)}/revert`, { method: 'POST' });

/** 내가 올린·받은 내역 (근무 시작일 기준, 최대 42일) */
export const getMySwaps = (storeId: number, from: string, to: string) =>
  apiRequest<Swap[]>(`${storePath(storeId)}/swap-requests/me${period(from, to)}`);
