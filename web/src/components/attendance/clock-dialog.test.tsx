// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { WorkItem } from '@/api/attendance';
import { TodayCard } from '@/components/attendance/today-card';
import { button, cleanup, click, dialog, render, textOf, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ getMyToday: vi.fn(), clockIn: vi.fn(), clockOut: vi.fn() }));
vi.mock('@/api/attendance', async (original) => ({ ...(await original<typeof import('@/api/attendance')>()), ...api }));

const item = (overrides: Partial<WorkItem>): WorkItem => ({
  scheduleId: 1, attendanceId: null, memberId: 1, memberName: '박직원',
  scheduledStartAt: '2030-01-07T18:00:00', scheduledEndAt: '2030-01-07T22:00:00', breakMinutes: 0,
  clockInAt: null, clockOutAt: null, status: 'BEFORE_WORK', late: false, earlyLeave: false, unscheduled: false,
  workMinutes: null, originalClockInAt: null, originalClockOutAt: null, source: null, corrected: false,
  managerReviewed: false, pendingRequest: null, ...overrides,
});

beforeEach(() => {
  // 서울 2030-01-07 09:05 (일정 18:00 시작이라 지금 출근하면 일정에 연결되지 않는다)
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2030-01-07T00:05:00Z'));
  api.clockIn.mockResolvedValue({});
  api.clockOut.mockResolvedValue({});
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.clearAllMocks();
});

describe('출근·퇴근 다이얼로그 (jsdom)', () => {
  it('0시 이후 어제 시작한 야간 근무: 날짜를 붙여 보여 주고, 일정 외 근무 확인 없이 바로 출근한다', async () => {
    // 서울 2030-01-08 00:10, 일정 01-07 23:48 ~ 01-08 04:48
    vi.setSystemTime(new Date('2030-01-07T15:10:00Z'));
    api.getMyToday.mockResolvedValue([item({ scheduledStartAt: '2030-01-07T23:48:00', scheduledEndAt: '2030-01-08T04:48:00' })]);
    await render(<TodayCard storeId={1} onChanged={() => {}} />);

    const status = await waitFor(() => document.querySelector('[data-testid="today-status"]'));
    expect(textOf(status)).toContain('일정 1/7 23:48 ~ 익일 04:48');
    expect(textOf(status)).not.toContain('오늘 남은 근무 일정이 없어요');
    expect(button('일정 외 근무 시작')).toBeNull();

    await click(button('출근하기')!);
    await waitFor(() => api.clockIn.mock.calls.length > 0);
    expect(dialog()).toBeNull();
  });

  it('일정에 연결되지 않는 출근은 지금 시각을 크게 보여 주고 "출근하기"로 확인한다', async () => {
    api.getMyToday.mockResolvedValue([item({})]);
    await render(<TodayCard storeId={1} onChanged={() => {}} />);

    await click(await waitFor(() => button('출근하기')));
    const d = await waitFor(dialog);

    expect(textOf(d)).toContain('일정 외 근무로 출근할까요?');
    expect(d.querySelector('[data-testid="clock-time"]')?.textContent).toBe('09:05');
    await click(button('출근하기', d)!);
    await waitFor(() => api.clockIn.mock.calls.length > 0);
    expect(api.clockIn).toHaveBeenCalledWith(1);
  });

  it('닫기를 누르면 출근하지 않는다', async () => {
    api.getMyToday.mockResolvedValue([]);
    await render(<TodayCard storeId={1} onChanged={() => {}} />);

    await click(await waitFor(() => button('일정 외 근무 시작')));
    await click(button('닫기', await waitFor(dialog))!);
    await waitFor(() => !dialog());

    expect(api.clockIn).not.toHaveBeenCalled();
  });

  it('일정에 연결되는 출근은 다이얼로그 없이 바로 출근한다', async () => {
    api.getMyToday.mockResolvedValue([item({ scheduledStartAt: '2030-01-07T09:00:00', scheduledEndAt: '2030-01-07T13:00:00' })]);
    await render(<TodayCard storeId={1} onChanged={() => {}} />);

    await click(await waitFor(() => button('출근하기')));
    await waitFor(() => api.clockIn.mock.calls.length > 0);

    expect(dialog()).toBeNull();
  });

  it('퇴근은 "퇴근하기"로 확인한다', async () => {
    api.getMyToday.mockResolvedValue([item({
      scheduledStartAt: '2030-01-07T09:00:00', scheduledEndAt: '2030-01-07T13:00:00',
      attendanceId: 5, clockInAt: '2030-01-07T08:55:00', status: 'WORKING',
    })]);
    await render(<TodayCard storeId={1} onChanged={() => {}} />);

    await click(await waitFor(() => button('퇴근하기')));
    const d = await waitFor(dialog);

    expect(textOf(d)).toContain('퇴근할까요?');
    expect(d.querySelector('[data-testid="clock-time"]')?.textContent).toBe('09:05');
    await click(button('퇴근하기', d)!);
    await waitFor(() => api.clockOut.mock.calls.length > 0);
  });
});
