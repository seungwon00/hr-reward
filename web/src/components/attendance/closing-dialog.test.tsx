// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ClosingMonth } from '@/api/closing';
import { ClosingPanel } from '@/components/attendance/closing-panel';
import { button, cleanup, click, dialog, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ getClosingMonth: vi.fn(), closeMonth: vi.fn(), cancelClosing: vi.fn() }));
vi.mock('@/api/closing', async (original) => ({ ...(await original<typeof import('@/api/closing')>()), ...api }));

const MONTH: ClosingMonth = {
  yearMonth: '2029-12', periodStart: '2029-12-01', periodEnd: '2029-12-31', status: 'OPEN', closing: null,
  summaries: [], blockers: [], history: [], closable: true, cancelable: false, rewards: null, corrections: [],
  pendingCorrectionCount: 0, swaps: [], payrollWarnings: [],
};

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2030-01-10T03:00:00Z')); // 기본 월 = 지난달 2029-12
  api.getClosingMonth.mockResolvedValue(MONTH);
  api.closeMonth.mockResolvedValue({ ...MONTH, status: 'OPEN' });
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.clearAllMocks();
});

const renderPanel = () => render(
  <ClosingPanel storeId={1} isOwner tabs={null} canRevert={() => false} onShowPending={() => {}} />,
);

describe('근태 마감 다이얼로그 (jsdom)', () => {
  it('빨간 "마감하기" 버튼으로 확인하면 마감한다', async () => {
    await renderPanel();

    await click(await waitFor(() => button('마감하기')));
    const d = await waitFor(dialog);
    const confirmButton = button('마감하기', d)!;

    expect(textOf(d)).toContain('2029년 12월 근태를 마감할까요?');
    expect(confirmButton.className).toContain('text-destructive');
    await click(confirmButton);
    await waitFor(() => api.closeMonth.mock.calls.length > 0);
    expect(api.closeMonth).toHaveBeenCalledWith(1, '2029-12');
  });

  it('닫기를 누르면 마감하지 않는다', async () => {
    await renderPanel();

    await click(await waitFor(() => button('마감하기')));
    await click(button('닫기', await waitFor(dialog))!);
    await waitFor(() => !dialog());

    expect(api.closeMonth).not.toHaveBeenCalled();
  });

  it('매장 규모를 고르지 않아 급여를 확정할 수 없으면 마감 버튼을 막고 설정 바로가기를 보인다', async () => {
    api.getClosingMonth.mockResolvedValue({
      ...MONTH, closable: false,
      payrollWarnings: [{ code: 'WORKFORCE_SIZE_NOT_SET', memberId: null, memberName: null, count: null, blocking: true }],
    });
    await renderPanel();

    const close = await waitFor(() => button('마감하기'));
    expect(close.hasAttribute('disabled')).toBe(true);
    const link = [...document.querySelectorAll('a')].find((a) => textOf(a) === '매장 급여 설정으로 가기');
    expect(link?.getAttribute('href')).toBe('/stores/1/manage#pay-settings');
  });
});
