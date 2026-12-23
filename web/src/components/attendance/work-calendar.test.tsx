// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { WorkItem } from '@/api/attendance';
import { WorkCalendar } from '@/components/attendance/work-calendar';
import { cleanup, render, waitFor } from '@/test/dom';

// 내 근무 달력: 보고 있는 달에 근무가 없으면 달력 아래 안내 (앞뒤 달 칸의 근무는 세지 않는다)

const api = vi.hoisted(() => ({
  getMyRecords: vi.fn(), getMyCorrectionRequests: vi.fn(), getMySchedules: vi.fn(), getClosedPeriodsBetween: vi.fn(),
}));
vi.mock('@/api/attendance', async (o) => ({
  ...(await o<typeof import('@/api/attendance')>()), getMyRecords: api.getMyRecords, getMyCorrectionRequests: api.getMyCorrectionRequests,
}));
vi.mock('@/api/schedule', async (o) => ({ ...(await o<typeof import('@/api/schedule')>()), getMySchedules: api.getMySchedules }));
vi.mock('@/api/closing', async (o) => ({
  ...(await o<typeof import('@/api/closing')>()), getClosedPeriodsBetween: api.getClosedPeriodsBetween,
}));

const item = (startAt: string, endAt: string): WorkItem => ({
  scheduleId: 1, attendanceId: null, memberId: 1, memberName: '직원', scheduledStartAt: startAt, scheduledEndAt: endAt,
  breakMinutes: 0, clockInAt: null, clockOutAt: null, status: 'BEFORE_WORK', late: false, earlyLeave: false, unscheduled: false,
  workMinutes: null, originalClockInAt: null, originalClockOutAt: null, source: null, corrected: false, managerReviewed: false,
  pendingRequest: null,
});

beforeEach(() => {
  // 서울 2030-01-15 (1월 달력은 2029-12-31 월요일부터 그린다)
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date('2030-01-15T01:00:00Z'));
  api.getMyCorrectionRequests.mockResolvedValue([]);
  api.getMySchedules.mockResolvedValue([]);
  api.getClosedPeriodsBetween.mockResolvedValue([]);
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.clearAllMocks();
});

const notice = <p>근무 일정은 사장님이 정해요.</p>;
const shown = () => document.querySelector('[data-testid="calendar-empty"]');

describe('내 근무 달력: 그 달 일정이 없을 때', () => {
  it('근무가 없으면 달력 아래에 안내', async () => {
    api.getMyRecords.mockResolvedValue([]);
    await render(<WorkCalendar storeId={1} refreshKey={0} emptyNotice={notice} />);
    expect((await waitFor(shown))!.textContent).toBe('근무 일정은 사장님이 정해요.');
  });

  it('앞뒤 달 칸(12/31)의 근무만 있으면 이 달은 비어 있다고 본다', async () => {
    api.getMyRecords.mockResolvedValue([item('2029-12-31T09:00:00', '2029-12-31T18:00:00')]);
    await render(<WorkCalendar storeId={1} refreshKey={0} emptyNotice={notice} />);
    expect(await waitFor(shown)).not.toBeNull();
  });

  it('이 달에 근무가 있으면 안내 없음', async () => {
    api.getMyRecords.mockResolvedValue([item('2030-01-20T09:00:00', '2030-01-20T18:00:00')]);
    await render(<WorkCalendar storeId={1} refreshKey={0} emptyNotice={notice} />);
    await waitFor(() => document.querySelector('[data-testid="calendar-detail"]'));
    await waitFor(() => api.getMyRecords.mock.calls.length > 0);
    await new Promise((r) => setTimeout(r, 20));
    expect(shown()).toBeNull();
  });

  it('머리: 가운데 [◀ 이전 달] 2030년 1월 [다음 달 ▶], 요약·보기 크기는 오른쪽 칸', async () => {
    api.getMyRecords.mockResolvedValue([]);
    await render(<WorkCalendar storeId={1} refreshKey={0} />);
    const nav = await waitFor(() => document.querySelector('[data-testid="calendar-header"] [data-testid="calendar-nav"]'));
    const [prev, title, next] = [...nav!.children];
    expect(prev.getAttribute('aria-label')).toBe('이전 달');
    expect(title.textContent).toBe('2030년 1월');
    expect(next.getAttribute('aria-label')).toBe('다음 달');
    const right = document.querySelector('[data-testid="calendar-header"] [data-testid="calendar-actions"]')!;
    expect(right.querySelector('[data-testid="calendar-summary"]')).not.toBeNull();
  });
});
