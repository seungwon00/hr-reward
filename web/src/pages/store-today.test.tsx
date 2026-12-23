// @vitest-environment jsdom
import { Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { WorkItem, WorkStatus } from '@/api/attendance';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import AttendancePage from '@/pages/AttendancePage';
import TodayPage from '@/pages/TodayPage';
import { cleanup, render, textOf, waitFor } from '@/test/dom';

// 매장 "오늘" 요약 페이지 (설계 ui-refresh 12장 PR 3d): 숫자 요약·승인 대기 링크·권한별 표시,
// 예전 주소(attendance?tab=today)와 학원 오늘 화면은 그대로

const NOW = '2030-01-07T09:30:00';
const api = vi.hoisted(() => ({
  getMyStores: vi.fn(), getMembers: vi.fn(),
  getStoreToday: vi.fn(), getPendingCorrections: vi.fn(), getMyToday: vi.fn(),
  getTodayBoard: vi.fn(), getClosingMonth: vi.fn(),
}));
vi.mock('@/api/closing', async (o) => ({ ...(await o<typeof import('@/api/closing')>()), getClosingMonth: api.getClosingMonth }));
vi.mock('@/api/store', async (o) => ({ ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores, getMembers: api.getMembers }));
vi.mock('@/api/attendance', async (o) => ({
  ...(await o<typeof import('@/api/attendance')>()), getStoreToday: api.getStoreToday,
  getPendingCorrections: api.getPendingCorrections, getMyToday: api.getMyToday,
}));
vi.mock('@/api/studentAttendance', async (o) => ({
  ...(await o<typeof import('@/api/studentAttendance')>()), getTodayBoard: api.getTodayBoard,
}));
// 화면이 읽는 "지금"(서울)을 고정한다. 계산 함수(todaySummary 등)는 진짜를 쓴다
vi.mock('@/lib/attendance', async (o) => ({ ...(await o<typeof import('@/lib/attendance')>()), seoulNow: () => NOW }));
vi.mock('@/lib/currentUser', async (o) => ({
  ...(await o<typeof import('@/lib/currentUser')>()),
  useCurrentUser: () => ({ userId: 1, name: '사장', email: 'a@b.c', emailVerified: true }),
}));

const myStore = (type: StoreType, role: StoreRole): MyStore => ({
  storeId: 3, name: '한빛', type, role, status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
});

let seq = 0;
const work = (name: string, status: WorkStatus, overrides: Partial<WorkItem> = {}): WorkItem => ({
  scheduleId: ++seq, attendanceId: status === 'BEFORE_WORK' || status === 'ABSENT' ? null : seq, memberId: seq, memberName: name,
  scheduledStartAt: '2030-01-07T09:00:00', scheduledEndAt: '2030-01-07T18:00:00', breakMinutes: 60,
  clockInAt: status === 'BEFORE_WORK' || status === 'ABSENT' ? null : '2030-01-07T08:55:00',
  clockOutAt: status === 'COMPLETED' ? '2030-01-07T09:20:00' : null,
  status, late: false, earlyLeave: false, unscheduled: false, workMinutes: null,
  originalClockInAt: null, originalClockOutAt: null, source: null, corrected: false, managerReviewed: false, pendingRequest: null,
  ...overrides,
});
const ITEMS = [
  work('김근무', 'WORKING', { late: true }),
  work('이퇴근', 'COMPLETED'),
  work('박미출', 'BEFORE_WORK'),
  work('최예정', 'BEFORE_WORK', { scheduledStartAt: '2030-01-07T13:00:00', scheduledEndAt: '2030-01-07T18:00:00' }),
  work('정결근', 'ABSENT'),
  // 어제 근무(자정 전에 불러온 목록이 남아 있는 경우)는 오늘에 넣지 않는다
  work('어제밤', 'BEFORE_WORK', { scheduledStartAt: '2030-01-06T22:00:00', scheduledEndAt: '2030-01-07T02:00:00' }),
];

const page = (path: string) => render(
  <Routes>
    <Route path="/stores/:storeId/today" element={<TodayPage />} />
    <Route path="/stores/:storeId/attendance" element={<AttendancePage />} />
  </Routes>, { path },
);
const stats = () => Object.fromEntries([...document.querySelectorAll('[data-testid="stat"]')]
  .map((s) => [textOf(s.querySelector('dt')!), textOf(s.querySelector('dd')!)]));
const worker = (name: string) => [...document.querySelectorAll('[data-testid="today-worker"]')].find((li) => textOf(li).includes(name));

beforeEach(() => {
  api.getMyStores.mockResolvedValue([myStore('STORE', 'OWNER')]);
  api.getMembers.mockResolvedValue([]);
  api.getStoreToday.mockResolvedValue(ITEMS);
  api.getPendingCorrections.mockResolvedValue({ count: 2, requests: [] });
  api.getMyToday.mockResolvedValue([]);
  api.getTodayBoard.mockResolvedValue({ date: '2030-01-07', sessions: [] });
  // 근태 마감 탭: 불러오는 중으로 둔다 (탭 선택만 본다)
  api.getClosingMonth.mockReturnValue(new Promise(() => {}));
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe('매장 오늘 요약', () => {
  it('출근·지각·미출근·승인 대기 숫자와 승인 대기 링크', async () => {
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="today-workers"]'));

    expect(textOf(document.querySelector('h1')!)).toBe('오늘');
    // 미출근 = 시작 시각 지남 + 출근 기록 없음 (예정·결근·어제 근무는 세지 않음)
    expect(stats()).toEqual({ 출근: '2명', 지각: '1명', 미출근: '1명', '승인 대기': '2건' });
    expect(document.querySelector('[data-testid="pending-link"]')!.getAttribute('href')).toBe('/stores/3/attendance?tab=pending');
  });

  it('오늘 근무자: 시작 전은 "예정", 시작 지난 출근 전은 "미출근", 결근은 배지만. 어제 근무는 없다', async () => {
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="today-workers"]'));

    expect(textOf(worker('최예정')!)).toContain('예정');
    expect(textOf(worker('최예정')!)).not.toContain('미출근');
    expect(textOf(worker('박미출')!)).toContain('미출근');
    expect(textOf(worker('정결근')!)).toContain('결근');
    expect(textOf(worker('김근무')!)).toContain('지각');
    expect(worker('어제밤')).toBeUndefined();
  });

  it('사장님에게는 내 출퇴근 카드가 없고, 매니저에게는 있다', async () => {
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="today-workers"]'));
    expect(textOf(document.body)).not.toContain('내 출퇴근');
    expect(api.getMyToday).not.toHaveBeenCalled();

    api.getMyStores.mockResolvedValue([myStore('STORE', 'MANAGER')]);
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="today-status"]'));
    expect(textOf(document.body)).toContain('내 출퇴근');
  });

  it('승인 대기가 없으면 링크를 숨긴다', async () => {
    api.getPendingCorrections.mockResolvedValue({ count: 0, requests: [] });
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="today-workers"]'));
    expect(stats()['승인 대기']).toBe('0건');
    expect(document.querySelector('[data-testid="pending-link"]')).toBeNull();
  });

  it('오늘 근무가 없으면 빈 화면 + 근무표 짜기', async () => {
    api.getStoreToday.mockResolvedValue([]);
    await page('/stores/3/today');
    const empty = await waitFor(() => document.querySelector('[data-testid="empty-state"]'));
    expect(textOf(empty)).toContain('오늘 근무가 없어요');
    expect(empty.querySelector('a')!.getAttribute('href')).toBe('/stores/3/schedules');
  });

  it('직원은 오늘 요약에 들어올 수 없다', async () => {
    api.getMyStores.mockResolvedValue([myStore('STORE', 'EMPLOYEE')]);
    await page('/stores/3/today');
    await waitFor(() => !document.querySelector('[data-testid="page-loading"]'));
    expect(document.querySelector('h1')).toBeNull();
    expect(api.getStoreToday).not.toHaveBeenCalled();
  });
});

describe('자정을 넘긴 야간 근무 (지금 01-07 09:30)', () => {
  const overnight = { scheduledStartAt: '2030-01-06T23:48:00', scheduledEndAt: '2030-01-07T10:00:00' };

  it('어제 시작해 아직 안 끝난 근무: 근무 중이면 목록 + 출근 숫자 (#77 회귀), 날짜를 붙여 표시', async () => {
    api.getStoreToday.mockResolvedValue([
      work('야간근무', 'WORKING', { ...overnight, clockInAt: '2030-01-07T00:05:00', late: true }),
      work('야간미출', 'BEFORE_WORK', overnight),
    ]);
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="today-workers"]'));

    expect(stats()).toEqual({ 출근: '1명', 지각: '1명', 미출근: '1명', '승인 대기': '2건' });
    expect(textOf(worker('야간근무')!)).toContain('1/6 23:48 ~ 익일 10:00');
    expect(textOf(worker('야간미출')!)).toContain('미출근');
  });

  it('오래된 미퇴근은 목록에만 보이고 출근 숫자에는 세지 않는다', async () => {
    api.getStoreToday.mockResolvedValue([work('미퇴근', 'MISSING_CLOCK_OUT', {
      scheduledStartAt: '2030-01-05T09:00:00', scheduledEndAt: '2030-01-05T18:00:00', clockInAt: '2030-01-05T09:00:00',
    })]);
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="today-workers"]'));

    expect(stats()['출근']).toBe('0명');
    expect(textOf(worker('미퇴근')!)).toContain('1/5 09:00 ~ 18:00');
  });
});

describe('예전 주소와 학원은 그대로', () => {
  it('attendance?tab=today는 출퇴근 화면 오늘 탭이 열리고, 미출근·예정 숫자가 오늘 요약과 같다', async () => {
    await page('/stores/3/attendance?tab=today');
    await waitFor(() => document.querySelector('[data-testid="today-group-BEFORE_WORK"]'));

    expect(textOf(document.querySelector('h1')!)).toBe('출퇴근');
    expect(document.querySelector('[role="tab"][aria-selected="true"]')!.textContent).toBe('오늘');
    const count = (key: string) => textOf(document.querySelector(`[data-testid="today-group-${key}"] h3 span`)!);
    expect(count('BEFORE_WORK')).toBe('1');
    expect(count('SCHEDULED')).toBe('1');
    expect(textOf(document.querySelector('[data-testid="today-group-BEFORE_WORK"]')!)).toContain('박미출');
    expect(textOf(document.body)).not.toContain('어제밤');
  });

  it('학원의 /today는 기존 오늘 출석 화면', async () => {
    api.getMyStores.mockResolvedValue([myStore('ACADEMY', 'OWNER')]);
    await page('/stores/3/today');
    await waitFor(() => document.querySelector('[data-testid="kiosk-hint"]'));

    expect(textOf(document.querySelector('h1')!)).toBe('오늘 출석');
    expect(api.getTodayBoard).toHaveBeenCalledWith(3);
    expect(api.getStoreToday).not.toHaveBeenCalled();
  });
});

describe('출퇴근 탭 (?tab=, 설계 2.1)', () => {
  const selected = () => textOf(document.querySelector('[role="tab"][aria-selected="true"]')!);

  it.each([
    ['today', '오늘'], ['records', '직원별 기록'], ['pending', '승인 대기2'], ['closing', '근태 마감'],
  ])('예전 주소 ?tab=%s가 그대로 열린다', async (value, label) => {
    await page(`/stores/3/attendance?tab=${value}`);
    await waitFor(() => document.querySelector('[role="tablist"][aria-label="출퇴근 화면"]'));
    await waitFor(() => selected() === label);
    expect(selected()).toBe(label);
  });

  it('모르는 ?tab= 값이나 ?tab= 없음이면 첫 탭(오늘)', async () => {
    await page('/stores/3/attendance?tab=nope');
    await waitFor(() => document.querySelector('[role="tablist"][aria-label="출퇴근 화면"]'));
    expect(selected()).toBe('오늘');
    await page('/stores/3/attendance');
    await waitFor(() => document.querySelector('[role="tablist"][aria-label="출퇴근 화면"]'));
    expect(selected()).toBe('오늘');
  });

  it('승인 대기 건수는 탭 이름 옆 배지', async () => {
    await page('/stores/3/attendance');
    const badge = await waitFor(() => document.querySelector('[role="tab"] [data-testid="pending-count"]'));
    expect(textOf(badge)).toBe('2');
  });
});
