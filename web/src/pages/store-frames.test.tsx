// @vitest-environment jsdom
import { Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Schedule } from '@/api/schedule';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import SchedulePage, { WeekView } from '@/pages/SchedulePage';
import { cleanup, click, render, textOf, waitFor } from '@/test/dom';

// 매장·직원 화면 공통 틀 (설계 ui-refresh 12장 PR 3d-2): md(768px) 미만 표 → 카드, 빈 화면(역할별), ?tab=

const api = vi.hoisted(() => ({
  getMyStores: vi.fn(), getMembers: vi.fn(), getSchedules: vi.fn(), getClosedPeriodsBetween: vi.fn(),
}));
vi.mock('@/api/store', async (o) => ({ ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores, getMembers: api.getMembers }));
vi.mock('@/api/schedule', async (o) => ({ ...(await o<typeof import('@/api/schedule')>()), getSchedules: api.getSchedules }));
vi.mock('@/api/closing', async (o) => ({
  ...(await o<typeof import('@/api/closing')>()), getClosedPeriodsBetween: api.getClosedPeriodsBetween,
}));

const myStore = (role: StoreRole, type: StoreType = 'STORE'): MyStore => ({
  storeId: 3, name: '한빛', type, role, status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
});
/** /stores/3/{section} 화면을 그린다 */
const page = (section: string, element: React.ReactNode, query = '') =>
  render(<Routes><Route path={`/stores/:storeId/${section}`} element={element} /></Routes>, { path: `/stores/3/${section}${query}` });
const emptyState = () => waitFor(() => document.querySelector('[data-testid="empty-state"]'));

/** 화면 폭: wide면 md 이상. useMediaQuery가 첫 렌더에 읽는 matchMedia를 바꾼다 */
function mockWidth(wide: boolean) {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: query.includes('min-width: 48rem') ? wide : false,
    media: query, addEventListener: () => {}, removeEventListener: () => {},
  }));
}

beforeEach(() => {
  mockWidth(false);
  api.getMyStores.mockResolvedValue([myStore('OWNER')]);
  api.getMembers.mockResolvedValue([]);
  api.getSchedules.mockResolvedValue([]);
  api.getClosedPeriodsBetween.mockResolvedValue([]);
});
afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

// 2026-12-14(월) 주. 12/16(수)은 근태 마감
const DATES = ['2026-12-14', '2026-12-15', '2026-12-16', '2026-12-17', '2026-12-18', '2026-12-19', '2026-12-20'];
const schedule = (scheduleId: number, memberId: number, startAt: string, endAt: string): Schedule => ({
  scheduleId, memberId, memberName: memberId === 1 ? '김직원' : '이직원', startAt, endAt, breakMinutes: 30, workMinutes: 210, swap: null,
});
const board = {
  rows: [{ memberId: 1, name: '김직원', active: true }, { memberId: 2, name: '이직원', active: true }],
  schedules: [
    schedule(1, 1, '2026-12-15T09:00:00', '2026-12-15T13:00:00'),
    schedule(2, 2, '2026-12-16T18:00:00', '2026-12-17T02:00:00'),
  ],
  closed: [],
};

describe('근무표: 모바일 요일 카드', () => {
  const editorFor = vi.fn((_target: unknown, trigger: React.ReactElement) => trigger);
  const week = () => render(<WeekView dates={DATES} board={board} today="2026-12-14"
    isLocked={(d) => d === '2026-12-16'} editorFor={editorFor} />);

  it('md 미만이면 표 대신 요일 카드 7장 + 주간 합계', async () => {
    await week();
    expect(document.querySelector('table')).toBeNull();
    const cards = [...document.querySelectorAll('[data-testid="day-card"]')];
    expect(cards).toHaveLength(7);
    expect(textOf(cards[0])).toContain('12/14 (월)');
    expect(textOf(cards[0])).toContain('오늘');
    expect(textOf(cards[0])).toContain('근무 없음');
    expect(textOf(cards[1])).toContain('김직원');
    expect(textOf(cards[1])).toContain('09:00 ~ 13:00');
    expect(document.querySelectorAll('[data-testid="weekly-total-card"]')).toHaveLength(2);
  });

  it('칸을 누르면 표와 같은 editorFor로 수정·추가 (요일 카드의 추가는 그 날짜로)', async () => {
    await week();
    expect(document.querySelector('[aria-label="김직원 12/15 (화) 09:00 ~ 13:00 · 휴게 30분 수정"]')).not.toBeNull();
    expect(editorFor).toHaveBeenCalledWith(expect.objectContaining({ mode: 'edit', schedule: board.schedules[0] }), expect.anything());
    expect(editorFor).toHaveBeenCalledWith({ mode: 'new', date: '2026-12-14' }, expect.anything());
    await click(document.querySelector('[aria-label="12/14 (월) 근무 추가"]')!);
  });

  it('마감된 날은 표와 같이 추가·수정을 막는다', async () => {
    editorFor.mockClear();
    await week();
    const locked = [...document.querySelectorAll('[data-testid="day-card"]')][2];
    expect(locked.querySelector('[data-testid="day-locked"]')).not.toBeNull();
    const chip = locked.querySelector('button')!;
    expect(chip.disabled).toBe(true);
    expect(chip.getAttribute('aria-label')).toBe('이직원 12/16 (수) 18:00 ~ 익일 02:00 · 휴게 30분 근태 마감됨');
    expect(locked.querySelector('[aria-label$="근무 추가"]')).toBeNull();
    expect(editorFor).not.toHaveBeenCalledWith({ mode: 'new', date: '2026-12-16' }, expect.anything());
    expect(editorFor).not.toHaveBeenCalledWith(expect.objectContaining({ schedule: board.schedules[1] }), expect.anything());
  });

  it('md 이상이면 기존 주간 표', async () => {
    mockWidth(true);
    await week();
    expect(document.querySelector('table')).not.toBeNull();
    expect(document.querySelector('[data-testid="week-cards"]')).toBeNull();
  });
});

describe('근무표 화면', () => {
  it('근무할 사람이 없으면 빈 화면 + 초대 코드 만들기', async () => {
    await page('schedules', <SchedulePage />);
    const empty = await emptyState();
    expect(textOf(empty)).toContain('근무 중인 직원이 없어요');
    expect(empty.querySelector('a')!.getAttribute('href')).toBe('/stores/3/manage#invitation');
  });

  it('도구 줄: 주 이동은 한 줄, 지난주 복사·근무 추가는 다음 줄 (좁은 화면에서 세로로 쌓임)', async () => {
    await page('schedules', <SchedulePage />);
    const toolbar = await waitFor(() => document.querySelector('[data-testid="schedule-toolbar"]'));
    expect(toolbar.className).toContain('flex-col');
    expect(toolbar.className).toContain('sm:flex-row');
    const [nav, actions] = [...toolbar.children];
    expect(nav.querySelector('[aria-label="이전 주"]')).not.toBeNull();
    expect(textOf(actions)).toContain('지난주 복사');
  });
});
