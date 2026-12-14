// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { CorrectionRequest } from '@/api/attendance';
import { PendingCorrectionsPanel } from '@/components/attendance/pending-corrections-panel';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ getPendingCorrections: vi.fn(), approveCorrection: vi.fn(), rejectCorrection: vi.fn() }));
vi.mock('@/api/attendance', async (original) => ({ ...(await original<typeof import('@/api/attendance')>()), ...api }));

const REQUEST: CorrectionRequest = {
  requestId: 10, type: 'EDIT', status: 'PENDING', pendingReason: 'APPROVAL_MODE', memberId: 2, memberName: '박직원',
  attendanceId: 5, scheduleId: 3, scheduledStartAt: '2030-01-07T09:00:00', scheduledEndAt: '2030-01-07T18:00:00',
  currentClockInAt: '2030-01-07T09:10:00', currentClockOutAt: '2030-01-07T18:00:00', originalClockInAt: '2030-01-07T09:10:00',
  originalClockOutAt: '2030-01-07T18:00:00', requestedClockInAt: '2030-01-07T09:00:00', requestedClockOutAt: '2030-01-07T18:00:00',
  attributedDate: '2030-01-07', originalAttributedDate: '2030-01-07', reasonCode: 'FORGOT_CLOCK_IN', reasonText: null,
  requestedAt: '2030-01-07T19:00:00', decidedAt: null, decisionNote: null,
};

beforeEach(() => {
  api.getPendingCorrections.mockResolvedValue({ count: 1, requests: [REQUEST] });
  api.rejectCorrection.mockResolvedValue({});
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

async function openRejectDialog() {
  await render(<PendingCorrectionsPanel storeId={1} isOwner myMemberId={1} tabs={null} onChanged={() => {}} />);
  await click(await waitFor(() => button('거절')));
  return waitFor(dialog);
}

describe('수정 요청 거절 다이얼로그 (jsdom)', () => {
  it('거절 사유(선택, 200자)를 입력해 거절하면 사유가 요청에 들어간다', async () => {
    const d = await openRejectDialog();

    expect(textOf(d)).toContain('박직원님의 요청을 거절할까요?');
    expect(d.querySelector('[data-testid="prompt-count"]')!.textContent).toBe('0/200');
    await type(d.querySelector('textarea')!, '출근 기록과 CCTV 시각이 달라요');
    await click(button('거절', d)!);

    await waitFor(() => api.rejectCorrection.mock.calls.length > 0);
    expect(api.rejectCorrection).toHaveBeenCalledWith(1, 10, '출근 기록과 CCTV 시각이 달라요');
  });

  it('사유를 비워 두면 null로 보낸다', async () => {
    const d = await openRejectDialog();
    await click(button('거절', d)!);

    await waitFor(() => api.rejectCorrection.mock.calls.length > 0);
    expect(api.rejectCorrection).toHaveBeenCalledWith(1, 10, null);
  });

  it('닫기면 요청이 나가지 않는다', async () => {
    const d = await openRejectDialog();
    await type(d.querySelector('textarea')!, '사유');
    await click(button('닫기', d)!);
    await waitFor(() => !dialog());

    expect(api.rejectCorrection).not.toHaveBeenCalled();
  });
});
