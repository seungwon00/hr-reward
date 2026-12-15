import { ApiError } from '@/api/client';
import type {
  CorrectionAction, CorrectionPendingReason, CorrectionReason, CorrectionRequest, CorrectionResult, WorkItem,
} from '@/api/attendance';
import { clockTime } from '@/lib/attendance';
import { dayLabel } from '@/lib/schedule';
import { josa, type OrgTerms, termsFor } from '@/lib/orgTerms';

// 출퇴근 기록 수정 화면 계산. 시각은 서버와 같은 Asia/Seoul 로컬 시각 문자열("YYYY-MM-DDTHH:mm:ss")로 다룬다

/** 빠른 선택 사유 (아무것도 안 골라도 된다) */
export const REASON_OPTIONS: { code: CorrectionReason; label: string }[] = [
  { code: 'FORGOT_CLOCK_IN', label: '출근 버튼 깜빡함' },
  { code: 'FORGOT_CLOCK_OUT', label: '퇴근 버튼 깜빡함' },
  { code: 'WRONG_TIME', label: '시각을 잘못 눌렀음' },
  { code: 'OTHER', label: '기타' },
];

export const reasonLabel = (code: CorrectionReason | null, text: string | null) => {
  const label = REASON_OPTIONS.find((o) => o.code === code)?.label;
  if (label && text) return `${label} · ${text}`;
  return label ?? text ?? '사유 없음';
};

export const ACTION_LABEL: Record<CorrectionAction, string> = {
  EDITED: '수정',
  ADDED: '기록 추가',
  REQUESTED: '승인 요청',
  APPROVED: '승인',
  REJECTED: '거절',
  CANCELLED: '요청 취소',
  REVERTED: '원본으로 되돌림',
  VOIDED: '무효 처리',
};

export const pendingReasonLabel = (reason: CorrectionPendingReason, terms: OrgTerms = termsFor('STORE')) =>
  reason === 'APPROVAL_MODE' ? `승인 후 반영 ${terms.org}` : `${terms.owner}이 확인한 기록`;

/** "YYYY-MM-DDTHH:mm:ss" → datetime-local 입력값 "YYYY-MM-DDTHH:mm" */
export const toInputValue = (dateTime: string | null) => (dateTime ? dateTime.slice(0, 16) : '');

/** datetime-local 입력값 → 서버로 보낼 "YYYY-MM-DDTHH:mm:00". 원래 초가 있던 값을 그대로 두면 초를 지키지 않는다 */
export const fromInputValue = (value: string) => (value.length === 16 ? `${value}:00` : value);

/**
 * 폼 검증 (최종 판단은 서버). 비어 있음 → 퇴근이 출근보다 빠름 → 미래 시각 순서로 하나만 알려 준다.
 * now는 서울 기준 현재 시각
 */
export function correctionFormError(clockIn: string, clockOut: string, now: string): string | null {
  if (!clockIn || !clockOut) return '출근과 퇴근 시각을 모두 입력해 주세요.';
  const inAt = fromInputValue(clockIn);
  const outAt = fromInputValue(clockOut);
  if (outAt <= inAt) return '퇴근 시각은 출근 시각보다 늦어야 해요.';
  if (outAt > now) return '아직 지나지 않은 시각으로는 고칠 수 없어요.';
  return null;
}

/** 기록 수정 버튼: 기록이 있고, 근무 중이 아니고, 대기 요청이 없을 때 (마감 여부는 화면이 따로 본다) */
export const canEditRecord = (item: WorkItem) =>
  item.attendanceId !== null && item.status !== 'WORKING' && item.pendingRequest === null;

/** 이 일정에 기록 추가: 결근으로 끝난 일정 (기록·대기 요청 없음) */
export const canAddToSchedule = (item: WorkItem) =>
  item.attendanceId === null && item.scheduleId !== null && item.status === 'ABSENT' && item.pendingRequest === null;

/** 근무 항목이 없는 지난 날에 일정 외 근무 추가 */
export const canAddOnDate = (date: string, today: string, items: WorkItem[]) => date < today && items.length === 0;

/** 기록 추가 폼의 처음 값: 일정이 있으면 일정 시각, 없으면 그날 09:00~18:00 */
export function addDefaults(date: string, item?: WorkItem): { clockIn: string; clockOut: string } {
  if (item?.scheduledStartAt && item.scheduledEndAt) {
    return { clockIn: toInputValue(item.scheduledStartAt), clockOut: toInputValue(item.scheduledEndAt) };
  }
  return { clockIn: `${date}T09:00`, clockOut: `${date}T18:00` };
}

/** 저장 결과 안내 */
export function resultMessage(result: CorrectionResult, terms: OrgTerms = termsFor('STORE')): string {
  if (result.result === 'APPLIED') return '반영했어요.';
  return result.pendingReason === 'MANAGER_REVIEWED'
    ? `${terms.owner}이 확인한 기록이라 승인이 필요해요. 승인되면 반영돼요.`
    : `승인 요청을 보냈어요. ${terms.owner}이나 ${josa(terms.manager, '이')} 승인하면 반영돼요.`;
}

/** 기록을 수정하기 전에 미리 알려 줄 안내 (직원·매니저 본인 기록) */
export const reviewedNotice = (item: WorkItem, own: boolean, terms: OrgTerms = termsFor('STORE')) =>
  own && item.managerReviewed ? `${terms.owner}이 확인한 기록이라 고치면 승인이 필요해요.` : null;

/** "09:00 ~ 18:00", 퇴근이 없으면 "09:00 ~ (퇴근 없음)". 날짜가 바뀌면 퇴근에 날짜를 붙인다 */
export function rangeLabel(clockIn: string | null, clockOut: string | null): string {
  if (!clockIn) return '-';
  if (!clockOut) return `${clockTime(clockIn)} ~ (퇴근 없음)`;
  const outDate = clockOut.slice(0, 10) !== clockIn.slice(0, 10) ? `${dayLabel(clockOut.slice(0, 10))} ` : '';
  return `${clockTime(clockIn)} ~ ${outDate}${clockTime(clockOut)}`;
}

/** 승인 대기 요청 목록 한 줄의 "지금 → 요청" */
export const requestChangeLabel = (r: CorrectionRequest) =>
  r.type === 'ADD'
    ? `기록 추가 ${rangeLabel(r.requestedClockInAt, r.requestedClockOutAt)}`
    : `${rangeLabel(r.currentClockInAt, r.currentClockOutAt)} → ${rangeLabel(r.requestedClockInAt, r.requestedClockOutAt)}`;

/** 승인할 수 없는 요청인지: 매니저 본인 요청은 사장님만 승인한다 */
export const isOwnRequest = (r: CorrectionRequest, myMemberId: number | null) => myMemberId !== null && r.memberId === myMemberId;

/**
 * 수정 화면의 API 에러 문구. 403은 공통 처리(매장 선택 화면으로 이동)로 보내지 않고 그 자리에서 알려 준다
 * (매니저가 사장님 기록을 고치려 했거나 본인 요청을 승인하려 한 경우라 권한이 사라진 게 아니다)
 */
export function inlineForbiddenMessage(error: unknown, terms: OrgTerms = termsFor('STORE')): string | null {
  if (!(error instanceof ApiError) || error.status !== 403) return null;
  if (error.code === 'T013') return `본인 요청은 ${terms.owner}만 승인할 수 있어요.`;
  if (error.code === 'C005') return `권한이 없어요. ${josa(terms.manager, '은')} ${terms.owner} 기록을 고칠 수 없어요.`;
  return null;
}
