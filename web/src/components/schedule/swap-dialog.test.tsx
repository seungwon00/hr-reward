// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { OpenSwap, TakePreview } from '@/api/swap';
import { OpenSwapsBadge } from '@/components/schedule/swap-panels';
import { button, cleanup, click, dialog, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({
  getOpenSwaps: vi.fn(),
  getTakePreview: vi.fn(),
  takeSwap: vi.fn(),
}));
vi.mock('@/api/swap', async (original) => ({ ...(await original<typeof import('@/api/swap')>()), ...api }));

// 2026-12-18은 금요일
const SWAP: OpenSwap = {
  swapId: 7, scheduleId: 70, shiftStartAt: '2026-12-18T18:00:00', shiftEndAt: '2026-12-18T22:00:00',
  shiftBreakMinutes: 0, workMinutes: 240, originalMemberId: 2, originalMemberName: '정직원',
  requestedAt: '2026-12-14T10:00:00', takeable: true, blockReason: null,
};
const PREVIEW: TakePreview = {
  swapId: 7, weekStart: '2026-12-14', weekMinutesBefore: 840, weekMinutesAfter: 1080,
  warnings: ['NEW_WEEKLY_HOLIDAY', 'OVER_52_HOURS'],
};

beforeEach(() => {
  api.getOpenSwaps.mockResolvedValue([SWAP]);
  api.getTakePreview.mockResolvedValue(PREVIEW);
  api.takeSwap.mockResolvedValue({});
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

async function openTakeDialog(onChanged = vi.fn()) {
  await render(<OpenSwapsBadge storeId={1} refreshKey={0} onChanged={onChanged} />);
  await click(await waitFor(() => document.querySelector('[data-testid="open-swaps-badge"]')));
  await click(button('받기')!);
  return waitFor(dialog);
}

describe('대타 받기 다이얼로그 (jsdom)', () => {
  it('근무 날짜·시간과 주휴·52시간 경고를 보여 준다', async () => {
    const d = await openTakeDialog();

    expect(textOf(d)).toContain('이 근무를 가져올까요?');
    expect(d.querySelector('[data-testid="take-shift"]')?.textContent).toBe('12/18(금) 18:00–22:00');
    expect([...d.querySelectorAll('[data-testid="take-warning"]')].map(textOf))
      .toEqual(['이번 주 15시간을 넘어 주휴수당 대상이 돼요', '이번 주 52시간을 넘어요']);
  });

  it('닫기를 누르면 받지 않는다', async () => {
    const onChanged = vi.fn();
    const d = await openTakeDialog(onChanged);

    await click(button('닫기', d)!);
    await waitFor(() => !dialog());

    expect(api.takeSwap).not.toHaveBeenCalled();
    expect(onChanged).not.toHaveBeenCalled();
  });

  it('가져오기를 누르면 받고, 안내 후 근무 화면을 다시 불러오게 한다', async () => {
    const onChanged = vi.fn();
    const d = await openTakeDialog(onChanged);
    api.getOpenSwaps.mockResolvedValue([]);

    await click(button('가져오기', d)!);

    await waitFor(() => document.body.textContent?.includes('12/18(금) 18:00–22:00 근무를 가져왔어요.'));
    expect(api.takeSwap).toHaveBeenCalledWith(1, 7);
    expect(onChanged).toHaveBeenCalledOnce();
  });
});
