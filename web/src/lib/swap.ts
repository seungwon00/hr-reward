import { ApiError } from '@/api/client';
import { toErrorView } from '@/api/errorMessage';
import type { OpenSwap, ScheduleSwap, Swap, SwapBlockReason, TakePreview, TakeWarning } from '@/api/swap';
import { addDays, businessDate, dayLabel, shiftTimes, weekStartOf } from '@/lib/schedule';

// 대타 구하기 화면 계산·문구. 시각은 서울 기준 로컬 시각 문자열로 비교한다

/** 배지 숫자: 지금 받을 수 있는 건수 (내 근무·겹치는 근무 제외) */
export const takeableCount = (swaps: OpenSwap[]) => swaps.filter((s) => s.takeable).length;

export const BLOCK_REASON_LABEL: Record<SwapBlockReason, string> = {
  OWN_SHIFT: '내 근무예요',
  OVERLAP: '이 시간에 근무가 있어요',
};

/** "12/18(금) 18:00–22:00", 자정을 넘으면 "12/18(금) 22:00–익일 06:00" */
export function swapShiftLabel(startAt: string, endAt: string): string {
  const { start, end } = shiftTimes(startAt, endAt);
  const nextDay = businessDate(endAt) !== businessDate(startAt);
  return `${dayLabel(businessDate(startAt)).replace(' ', '')} ${start}–${nextDay ? '익일 ' : ''}${end}`;
}

export const WARNING_MESSAGE: Record<TakeWarning, string> = {
  NEW_WEEKLY_HOLIDAY: '이번 주 15시간을 넘어 주휴수당 대상이 돼요',
  OVER_52_HOURS: '이번 주 52시간을 넘어요',
};

/** 받기 확인 창 내용: 가져올 근무(크게), 원래 담당자, 주휴·52시간 경고(있을 때만) */
export interface TakeConfirmContent {
  shift: string;
  originalMemberName: string;
  warnings: string[];
}

export function takeConfirmContent(
  swap: Pick<OpenSwap, 'shiftStartAt' | 'shiftEndAt' | 'originalMemberName'>, preview: TakePreview,
): TakeConfirmContent {
  return {
    shift: swapShiftLabel(swap.shiftStartAt, swap.shiftEndAt),
    originalMemberName: swap.originalMemberName,
    warnings: preview.warnings.map((w) => WARNING_MESSAGE[w]),
  };
}

// 받기에서 자주 나는 에러는 상황에 맞는 문구로 (그 외 W 코드는 errorMessage.ts 문구)
const TAKE_ERROR_MESSAGE: Record<string, string> = {
  W003: '이 시간에 이미 근무가 있어 받을 수 없어요.',
  W005: '원래 담당자가 이미 출근한 근무라 받을 수 없어요.',
  W008: '이미 다른 분이 받았어요.',
  W009: '이미 시작한 근무라 받을 수 없어요.',
};

// 목록이 낡아서 난 에러: 안내 후 목록을 새로 불러온다
const TAKE_STALE_CODES = new Set(['W003', 'W005', 'W006', 'W007', 'W008', 'W009', 'W010', 'W013', 'K001', 'M001']);

/** 일정이 방금 바뀜(담당자 변경 등). 안내 후 다시 불러온다 */
export const SCHEDULE_CHANGED_CODE = 'W013';

export type TakeOutcome =
  | { kind: 'taken' }
  | { kind: 'dismissed' }
  | { kind: 'failed'; message: string };

/**
 * 받기: 미리보기 → 확인 창 → 받기. 목록이 낡아서 실패하면(W008 등) 안내 문구를 돌려주고 reload를 부른다.
 * 그 외 에러(로그인 만료·권한 등)는 그대로 던져 화면 공통 처리에 맡긴다
 */
export async function takeWithConfirm(swap: OpenSwap, deps: {
  preview: (swapId: number) => Promise<TakePreview>;
  /** 확인 다이얼로그. 확인이면 true */
  confirm: (content: TakeConfirmContent) => Promise<boolean>;
  take: (swapId: number) => Promise<unknown>;
  reload: () => Promise<unknown> | void;
}): Promise<TakeOutcome> {
  try {
    const preview = await deps.preview(swap.swapId);
    if (!(await deps.confirm(takeConfirmContent(swap, preview)))) return { kind: 'dismissed' };
    await deps.take(swap.swapId);
    await deps.reload();
    return { kind: 'taken' };
  } catch (e) {
    if (!(e instanceof ApiError) || !TAKE_STALE_CODES.has(e.code)) throw e;
    await deps.reload();
    return { kind: 'failed', message: TAKE_ERROR_MESSAGE[e.code] ?? toErrorView(e).message };
  }
}

/** 근무표 칩 표시: OPEN "대타 구함", TAKEN "대타 · 원래 OOO" */
export function swapChipLabel(swap: ScheduleSwap | null): string | null {
  if (!swap) return null;
  return swap.status === 'OPEN' ? '대타 구함' : `대타 · 원래 ${swap.originalMemberName}`;
}

/** 원래 담당자로 되돌리기: 대타로 받은(TAKEN) 근무, 시작 전, 마감 전만 (최종 판단은 서버) */
export const canRevertSwap = (schedule: { startAt: string; swap: ScheduleSwap | null }, now: string, locked: boolean) =>
  schedule.swap?.status === 'TAKEN' && now < schedule.startAt && !locked;

/** 대타 올리기: 시작 전이고 이미 구하는 중이 아닐 때 (대타로 받은 근무도 다시 올릴 수 있다) */
export const canOpenSwap = (schedule: { startAt: string; swap: ScheduleSwap | null }, now: string) =>
  now < schedule.startAt && schedule.swap?.status !== 'OPEN';

const CANCEL_REASON_LABEL: Record<string, string> = {
  SCHEDULE_CHANGED: '일정 변경으로 취소',
  SCHEDULE_DELETED: '일정 삭제로 취소',
  MEMBER_LEFT: '퇴사로 취소',
};

/** 대타 상태 문구 (내역 표) */
export function swapStatusLabel(swap: Pick<Swap, 'status' | 'cancelReason'>): string {
  switch (swap.status) {
    case 'OPEN':
      return '구하는 중';
    case 'TAKEN':
      return '확정';
    case 'REVERTED':
      return '되돌림';
    case 'EXPIRED':
      return '못 구함 (시작 시각 지남)';
    case 'CANCELLED':
      return (swap.cancelReason && CANCEL_REASON_LABEL[swap.cancelReason]) ?? '취소';
  }
}

/** 내 대타 내역 조회 기간: 지난 2주 ~ 앞으로 4주 (서버 최대 42일) */
export function swapHistoryRange(today: string) {
  const from = addDays(weekStartOf(today), -14);
  return { from, to: addDays(from, 41) };
}
