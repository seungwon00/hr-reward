import { describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/api/client';
import type { OpenSwap, TakePreview } from '@/api/swap';
import {
  canOpenSwap, canRevertSwap, swapChipLabel, swapHistoryRange, swapShiftLabel, swapStatusLabel, takeableCount,
  takeConfirmMessage, takeWithConfirm,
} from '@/lib/swap';

// 2026-12-18은 금요일
const open = (overrides: Partial<OpenSwap> = {}): OpenSwap => ({
  swapId: 7, scheduleId: 70, shiftStartAt: '2026-12-18T18:00:00', shiftEndAt: '2026-12-18T22:00:00',
  shiftBreakMinutes: 0, workMinutes: 240, originalMemberId: 2, originalMemberName: '김직원',
  requestedAt: '2026-12-14T10:00:00', takeable: true, blockReason: null, ...overrides,
});

const preview = (warnings: TakePreview['warnings']): TakePreview => ({
  swapId: 7, weekStart: '2026-12-14', weekMinutesBefore: 14 * 60, weekMinutesAfter: 18 * 60, warnings,
});

describe('배지 건수', () => {
  it('받을 수 있는(takeable) 것만 센다: 내 근무·겹치는 근무는 목록에만 보이고 숫자에서 빠진다', () => {
    const swaps = [
      open({ swapId: 1 }),
      open({ swapId: 2, takeable: false, blockReason: 'OWN_SHIFT' }),
      open({ swapId: 3, takeable: false, blockReason: 'OVERLAP' }),
      open({ swapId: 4 }),
    ];

    expect(takeableCount(swaps)).toBe(2);
    expect(takeableCount([open({ takeable: false, blockReason: 'OWN_SHIFT' })])).toBe(0);
  });
});

describe('받기 확인 창 문구', () => {
  it('경고가 없으면 가져올 근무만', () => {
    expect(takeConfirmMessage(open(), preview([]))).toBe('12/18(금) 18:00–22:00 근무를 가져옵니다');
  });

  it('주휴 경고', () => {
    expect(takeConfirmMessage(open(), preview(['NEW_WEEKLY_HOLIDAY']))).toBe(
      '12/18(금) 18:00–22:00 근무를 가져옵니다\n· 이번 주 15시간을 넘어 주휴수당 대상이 돼요',
    );
  });

  it('52시간 경고', () => {
    expect(takeConfirmMessage(open(), preview(['OVER_52_HOURS']))).toBe(
      '12/18(금) 18:00–22:00 근무를 가져옵니다\n· 이번 주 52시간을 넘어요',
    );
  });

  it('둘 다면 두 줄 모두', () => {
    expect(takeConfirmMessage(open(), preview(['NEW_WEEKLY_HOLIDAY', 'OVER_52_HOURS'])).split('\n')).toEqual([
      '12/18(금) 18:00–22:00 근무를 가져옵니다',
      '· 이번 주 15시간을 넘어 주휴수당 대상이 돼요',
      '· 이번 주 52시간을 넘어요',
    ]);
  });

  it('자정을 넘는 근무는 익일 표시', () => {
    expect(swapShiftLabel('2026-12-18T22:00:00', '2026-12-19T06:00:00')).toBe('12/18(금) 22:00–익일 06:00');
  });
});

describe('takeWithConfirm', () => {
  const deps = (overrides: Partial<Parameters<typeof takeWithConfirm>[1]> = {}) => ({
    preview: vi.fn(async () => preview(['OVER_52_HOURS'])),
    confirm: vi.fn(() => true),
    take: vi.fn(async () => undefined),
    reload: vi.fn(async () => undefined),
    ...overrides,
  });

  it('미리보기 경고를 확인 창에 보여 주고, 확인하면 받은 뒤 목록을 새로고침한다', async () => {
    const d = deps();

    await expect(takeWithConfirm(open(), d)).resolves.toEqual({ kind: 'taken' });

    expect(d.preview).toHaveBeenCalledWith(7);
    expect(d.confirm).toHaveBeenCalledWith(expect.stringContaining('이번 주 52시간을 넘어요'));
    expect(d.take).toHaveBeenCalledWith(7);
    expect(d.reload).toHaveBeenCalledOnce();
  });

  it('확인 창에서 취소하면 받지 않는다', async () => {
    const d = deps({ confirm: vi.fn(() => false) });

    await expect(takeWithConfirm(open(), d)).resolves.toEqual({ kind: 'dismissed' });

    expect(d.take).not.toHaveBeenCalled();
    expect(d.reload).not.toHaveBeenCalled();
  });

  it('W008이면 "이미 다른 분이 받았어요" 안내 후 목록을 새로고침한다', async () => {
    const d = deps({ take: vi.fn(async () => { throw new ApiError(409, 'W008', '이미 처리된 대타 요청입니다.'); }) });

    await expect(takeWithConfirm(open(), d)).resolves.toEqual({ kind: 'failed', message: '이미 다른 분이 받았어요.' });

    expect(d.reload).toHaveBeenCalledOnce();
  });

  it.each([
    ['W009', '이미 시작한 근무라 받을 수 없어요.'],
    ['W003', '이 시간에 이미 근무가 있어 받을 수 없어요.'],
    ['W005', '원래 담당자가 이미 출근한 근무라 받을 수 없어요.'],
    ['W010', '내 근무는 받을 수 없어요.'],
  ])('%s도 알맞은 문구 + 새로고침', async (code, message) => {
    const d = deps({ take: vi.fn(async () => { throw new ApiError(409, code, '서버 문구'); }) });

    await expect(takeWithConfirm(open(), d)).resolves.toEqual({ kind: 'failed', message });
    expect(d.reload).toHaveBeenCalledOnce();
  });

  it('미리보기에서 이미 처리된 요청(W008)이면 확인 창 없이 안내', async () => {
    const d = deps({ preview: vi.fn(async () => { throw new ApiError(409, 'W008', '이미 처리된 대타 요청입니다.'); }) });

    await expect(takeWithConfirm(open(), d)).resolves.toMatchObject({ kind: 'failed' });

    expect(d.confirm).not.toHaveBeenCalled();
    expect(d.reload).toHaveBeenCalledOnce();
  });

  it('로그인 만료 같은 그 외 에러는 화면 공통 처리로 던진다', async () => {
    const error = new ApiError(401, 'A002', '유효하지 않은 토큰입니다.');
    const d = deps({ take: vi.fn(async () => { throw error; }) });

    await expect(takeWithConfirm(open(), d)).rejects.toBe(error);
    expect(d.reload).not.toHaveBeenCalled();
  });
});

describe('근무표 대타 표시', () => {
  it('OPEN은 "대타 구함", TAKEN은 원래 담당자 이름', () => {
    expect(swapChipLabel({ swapId: 1, status: 'OPEN', originalMemberId: 2, originalMemberName: '김직원' })).toBe('대타 구함');
    expect(swapChipLabel({ swapId: 1, status: 'TAKEN', originalMemberId: 2, originalMemberName: '김직원' })).toBe('대타 · 원래 김직원');
    expect(swapChipLabel(null)).toBeNull();
  });

  const shift = (status: 'OPEN' | 'TAKEN' | null) => ({
    startAt: '2026-12-18T18:00:00',
    swap: status && { swapId: 1, status, originalMemberId: 2, originalMemberName: '김직원' },
  });

  it('되돌리기는 TAKEN·시작 전·마감 전만', () => {
    expect(canRevertSwap(shift('TAKEN'), '2026-12-18T17:59:59', false)).toBe(true);
    expect(canRevertSwap(shift('TAKEN'), '2026-12-18T18:00:00', false)).toBe(false);
    expect(canRevertSwap(shift('TAKEN'), '2026-12-14T09:00:00', true)).toBe(false);
    expect(canRevertSwap(shift('OPEN'), '2026-12-14T09:00:00', false)).toBe(false);
  });

  it('대타 올리기는 시작 전이고 구하는 중이 아닐 때 (받은 근무도 다시 올릴 수 있다)', () => {
    expect(canOpenSwap(shift(null), '2026-12-14T09:00:00')).toBe(true);
    expect(canOpenSwap(shift('TAKEN'), '2026-12-14T09:00:00')).toBe(true);
    expect(canOpenSwap(shift('OPEN'), '2026-12-14T09:00:00')).toBe(false);
    expect(canOpenSwap(shift(null), '2026-12-18T18:00:00')).toBe(false);
  });
});

describe('내역', () => {
  it('상태 문구 (자동 취소는 원인)', () => {
    expect(swapStatusLabel({ status: 'TAKEN', cancelReason: null })).toBe('확정');
    expect(swapStatusLabel({ status: 'REVERTED', cancelReason: null })).toBe('되돌림');
    expect(swapStatusLabel({ status: 'CANCELLED', cancelReason: 'USER' })).toBe('취소');
    expect(swapStatusLabel({ status: 'CANCELLED', cancelReason: 'SCHEDULE_DELETED' })).toBe('일정 삭제로 취소');
    expect(swapStatusLabel({ status: 'EXPIRED', cancelReason: null })).toBe('못 구함 (시작 시각 지남)');
  });

  it('조회 기간은 지난 2주 월요일부터 42일 (서버 최대)', () => {
    expect(swapHistoryRange('2026-12-17')).toEqual({ from: '2026-11-30', to: '2027-01-10' });
  });
});
