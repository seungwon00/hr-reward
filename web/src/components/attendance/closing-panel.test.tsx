import { describe, expect, it } from 'vitest';
import type { Swap } from '@/api/swap';
import { SwapHistoryTable } from '@/components/attendance/closing-panel';
import { markup, textOf } from '@/test/markup';

const swap = (overrides: Partial<Swap>): Swap => ({
  swapId: 1, scheduleId: 10, shiftStartAt: '2030-01-08T18:00:00', shiftEndAt: '2030-01-08T22:00:00',
  shiftBreakMinutes: 0, workMinutes: 240, status: 'TAKEN', originalMemberId: 1, originalMemberName: '김직원',
  takerMemberId: 2, takerMemberName: '이직원', requestedByName: '김직원', requestedAt: '2030-01-05T10:00:00',
  takenAt: '2030-01-06T09:00:00', cancelledByName: null, cancelledAt: null, cancelReason: null,
  revertedByName: null, revertedAt: null, expiredAt: null, ...overrides,
});

const rows = (html: string) =>
  [...html.matchAll(/<tr[^>]*data-testid="swap-row"[^>]*>(.*?)<\/tr>/g)]
    .map((m) => [...m[1].matchAll(/<td[^>]*>(.*?)<\/td>/g)].map((td) => textOf(td[1])));

describe('마감 대타 내역 표', () => {
  it('날짜·시간 / 원래 → 받은 사람 / 상태 / 올린 사람', () => {
    const html = markup(<SwapHistoryTable swaps={[
      swap({}),
      // 사장님이 대신 올렸고 나중에 되돌림
      swap({
        swapId: 2, shiftStartAt: '2030-01-10T22:00:00', shiftEndAt: '2030-01-11T06:00:00', requestedByName: '박사장',
        status: 'REVERTED', revertedByName: '박사장', revertedAt: '2030-01-09T12:00:00',
      }),
    ]} />);

    expect(textOf(html)).toContain('대타 내역 2건');
    expect(rows(html)).toEqual([
      ['1/8(화) 18:00–22:00', '김직원 → 이직원', '확정', '김직원'],
      ['1/10(목) 22:00–익일 06:00', '김직원 → 이직원', '되돌림 · 박사장', '박사장'],
    ]);
  });
});
