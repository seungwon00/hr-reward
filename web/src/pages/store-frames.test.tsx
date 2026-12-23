// @vitest-environment jsdom
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Schedule } from '@/api/schedule';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import type { ClosingMonth, MemberSummary } from '@/api/closing';
import type { PayrollMonth } from '@/api/payroll';
import { SummaryTable, SwapHistoryTable } from '@/components/attendance/closing-panel';
import { LaborCostTable } from '@/components/payroll/labor-cost-panel';
import PayrollPage from '@/pages/PayrollPage';
import SchedulePage, { WeekTimeView, WeekView } from '@/pages/SchedulePage';
import StoreCreatePage from '@/pages/StoreCreatePage';
import StoreJoinPage from '@/pages/StoreJoinPage';
import StoreManagePage from '@/pages/StoreManagePage';
import WorkPage from '@/pages/WorkPage';
import { act } from 'react';
import { cleanup, click, render, textOf, waitFor } from '@/test/dom';

// 매장·직원 화면 공통 틀 (설계 ui-refresh 12장 PR 3d-2): md(768px) 미만 표 → 카드, 빈 화면(역할별), ?tab=

const api = vi.hoisted(() => ({
  getMyStores: vi.fn(), getMembers: vi.fn(), getSchedules: vi.fn(), getClosedPeriodsBetween: vi.fn(),
  getMyStatements: vi.fn(), getPaySettings: vi.fn(), getAttendanceSettings: vi.fn(), getInvitation: vi.fn(),
  getMySchedules: vi.fn(), getMyRecords: vi.fn(),
}));
vi.mock('@/api/attendance', async (o) => ({
  ...(await o<typeof import('@/api/attendance')>()), getAttendanceSettings: api.getAttendanceSettings, getMyRecords: api.getMyRecords,
}));
// 내 근무 화면: 일정 목록·기록만 보려고 나머지 카드는 비운다
// 달력은 넘겨받은 빈 달 안내만 그린다 (달의 근무 판단은 work-calendar.test)
vi.mock('@/components/attendance/work-calendar', () => ({
  WorkCalendar: ({ emptyNotice }: { emptyNotice?: React.ReactNode }) => <div data-testid="calendar-empty">{emptyNotice}</div>,
}));
vi.mock('@/components/attendance/today-card', () => ({ TodayCard: () => null }));
vi.mock('@/components/attendance/reward-progress-card', () => ({ RewardProgressCard: () => null }));
vi.mock('@/components/payroll/my-payroll-card', () => ({ MyPayrollCard: () => null }));
vi.mock('@/components/schedule/swap-panels', () => ({
  OpenSwapsBadge: () => null, MySwapHistory: () => null, MyShiftSwapActions: () => null,
}));
vi.mock('@/api/payroll', async (o) => ({
  ...(await o<typeof import('@/api/payroll')>()), getMyStatements: api.getMyStatements, getPaySettings: api.getPaySettings,
}));
vi.mock('@/api/store', async (o) => ({
  ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores, getMembers: api.getMembers, getInvitation: api.getInvitation,
}));
vi.mock('@/api/schedule', async (o) => ({
  ...(await o<typeof import('@/api/schedule')>()), getSchedules: api.getSchedules, getMySchedules: api.getMySchedules,
}));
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
  api.getMyStatements.mockResolvedValue([]);
  api.getMySchedules.mockResolvedValue([]);
  api.getMyRecords.mockResolvedValue([]);
  // 설정 패널: 불러오는 중으로 둔다 (목차·순서만 본다)
  for (const f of [api.getPaySettings, api.getAttendanceSettings, api.getInvitation]) f.mockReturnValue(new Promise(() => {}));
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

  it('머리(CalendarHeader): 가운데 [◀] 기간 [▶] + 아래 "이번 주", 오른쪽 지난주 복사·근무 추가. 좁으면 줄을 넘기고 글자는 꺾지 않는다', async () => {
    await page('schedules', <SchedulePage />);
    const toolbar = await waitFor(() => document.querySelector('[data-testid="schedule-toolbar"]'));
    expect(toolbar.className).toContain('md:grid-cols-[1fr_auto_1fr]');
    const nav = toolbar.querySelector('[data-testid="calendar-nav"]')!;
    expect([...nav.children].map((el) => el.getAttribute('aria-label') ?? el.getAttribute('data-testid')))
      .toEqual(['이전 주', 'calendar-title', '다음 주']);
    const thisWeek = toolbar.querySelector('[data-testid="calendar-today"]')!;
    expect(textOf(thisWeek)).toBe('이번 주');
    expect(thisWeek.className).toContain('whitespace-nowrap');
    const actions = toolbar.querySelector('[data-testid="calendar-actions"]')!;
    expect(textOf(actions)).toContain('지난주 복사');
    // 320px에서 넘치지 않게: 줄 넘김 허용 + 좁은 화면에서는 버튼 옆 여백을 줄인다
    expect(actions.className).toContain('flex-wrap');
    expect(actions.querySelector('button')!.className).toContain('max-sm:px-3');
    // lg 미만에서는 기간을 요일 없이 짧게, 버튼 아이콘은 숨김
    const range = toolbar.querySelector('[data-testid="board-range"]')!;
    expect(textOf(range.querySelector('.lg\\:hidden')!)).toMatch(/^\d+\/\d+ ~ \d+\/\d+$/);
    expect(actions.querySelector('svg')!.getAttribute('class')).toContain('max-lg:hidden');
  });
});

const month = (rows: PayrollMonth['rows']): PayrollMonth => ({
  month: '2026-12', workforceSize: 'FIVE_OR_MORE', insuranceRatesProvisional: false,
  totals: { grossPay: 41280, totalDeduction: 1000, netPay: 40280, membersWithoutWage: 0 }, rows,
});
const laborRow = (memberId: number, name: string, withWage: boolean): PayrollMonth['rows'][number] => ({
  memberId, memberName: name, memberStatus: 'ACTIVE', deductionType: 'NONE', workMinutes: 240,
  estimatedMinutes: 0, overtimeMinutes: 0, nightMinutes: 0, holidayMinutes: 0, holidayOver8Minutes: 0,
  weeklyHolidayMinutes: 0, estimated: false,
  amounts: withWage ? { basePay: 41280, weeklyHolidayPay: 0, overtimePay: 0, nightPay: 0, holidayPay: 0, grossPay: 41280,
    incomeTax: 0, localIncomeTax: 0, nationalPension: 0, healthInsurance: 0, longTermCare: 0,
    employmentInsurance: 1000, totalDeduction: 1000, netPay: 40280 } : null,
  lines: [], warnings: withWage ? [] : ['WAGE_NOT_SET'], excludedItems: [],
});

describe('급여', () => {
  it('인건비: 총 인건비·실지급 합은 Stat, md 미만이면 표 대신 카드(이름 + 지급 총액 + 근무·실지급)', async () => {
    await render(<LaborCostTable storeId={3} data={month([laborRow(7, '김직원', true), laborRow(8, '이직원', false)])} />);
    expect(document.querySelector('table')).toBeNull();
    const stats = [...document.querySelectorAll('[data-testid="stat"]')].map((el) => textOf(el));
    expect(stats).toEqual(['2026년 12월 총 인건비41,280원', '실지급 합40,280원']);
    const cards = [...document.querySelectorAll('[data-testid="labor-card"]')];
    expect(textOf(cards[0])).toContain('김직원');
    expect(textOf(cards[0])).toContain('41,280원');
    expect(textOf(cards[0])).toContain('근무 4시간 · 공제 1,000원 · 실지급 40,280원');
    expect(textOf(cards[1])).toContain('시급을 정해 주세요');

    // 누르면 계산 근거
    await click(cards[0].querySelector('button')!);
    expect(cards[0].querySelector('button')!.getAttribute('aria-expanded')).toBe('true');
  });

  it('인건비: md 이상이면 표', async () => {
    mockWidth(true);
    await render(<LaborCostTable storeId={3} data={month([laborRow(7, '김직원', true)])} />);
    expect(document.querySelector('table')).not.toBeNull();
    expect(document.querySelector('[data-testid="labor-cards"]')).toBeNull();
  });

  it('내 명세서가 없으면 빈 화면, 직원에게는 버튼 없이 안내 (학원은 원장님)', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE')]);
    await page('payroll', <PayrollPage />);
    let empty = await emptyState();
    expect(textOf(empty)).toContain('아직 받은 명세서가 없어요');
    expect(textOf(empty)).toContain('사장님이 월 근태를 마감하면');
    expect(empty.querySelector('a, button')).toBeNull();

    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE', 'ACADEMY')]);
    await page('payroll', <PayrollPage />);
    empty = await emptyState();
    expect(textOf(empty)).toContain('원장님이 월 근태를 마감하면');
  });
});

describe('설정 (매장)', () => {
  const toc = () => [...document.querySelectorAll('[data-testid="settings-toc"] a')].map((a) => [textOf(a), a.getAttribute('href')]);
  const order = () => [...document.querySelectorAll('[data-settings-section]')].map((el) => el.getAttribute('data-settings-section'));

  it('사장님: 데스크톱 목차 + 초대·구성원 → 근태 → 급여', async () => {
    await page('manage', <StoreManagePage />);
    await waitFor(() => document.querySelector('[data-testid="settings-toc"]'));
    expect(toc()).toEqual([
      ['초대 코드', '#invitation'], ['직원', '#members'], ['근태 설정', '#attendance-settings'], ['급여 설정', '#pay-settings'],
    ]);
    expect(order()).toEqual(['invitation', 'members', 'attendance-settings', 'pay-settings']);
    // 목차는 데스크톱(lg)만
    expect(document.querySelector('[data-testid="settings-toc"]')!.className).toContain('hidden lg:block');
    // #pay-settings 바로가기 대상은 한 곳
    expect(document.querySelectorAll('#pay-settings')).toHaveLength(1);
  });

  it('매니저: 목차와 섹션에 초대·구성원만', async () => {
    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await page('manage', <StoreManagePage />);
    await waitFor(() => document.querySelector('[data-testid="settings-toc"]'));
    expect(toc().map(([label]) => label)).toEqual(['초대 코드', '직원']);
    expect(order()).toEqual(['invitation', 'members']);
  });
});

describe('내 근무: 빈 일정·빈 기록 (역할별)', () => {
  const openList = async () => {
    await page('work', <WorkPage />);
    const list = await waitFor(() => [...document.querySelectorAll<HTMLButtonElement>('[role="tab"]')].find((t) => textOf(t) === '목록'));
    await click(list);
  };
  const scheduleEmpty = () => waitFor(() => [...document.querySelectorAll('[data-testid="empty-state"]')]
    .find((el) => textOf(el).includes('근무 일정이 없어요')));

  it('직원: 버튼 없이 "사장님께 요청하세요"', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE')]);
    await openList();
    const empty = await scheduleEmpty();
    expect(textOf(empty)).toContain('근무 일정은 사장님이 정해요. 필요하면 사장님께 요청하세요.');
    expect(empty.querySelector('a, button')).toBeNull();
  });

  it('학원 강사: "원장님께 요청하세요"', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE', 'ACADEMY')]);
    await openList();
    expect(textOf(await scheduleEmpty())).toContain('원장님께 요청하세요');
  });

  it('매니저: 근무표로 가는 버튼', async () => {
    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await openList();
    const empty = await scheduleEmpty();
    expect(empty.querySelector('a')!.getAttribute('href')).toBe('/stores/3/schedules');
  });

  it('달력 보기: 그 달 일정이 없을 때 안내 한 줄. 직원은 요청 안내, 사장님·매니저는 "근무표에서 추가" 링크', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE', 'ACADEMY')]);
    await page('work', <WorkPage />);
    let hint = await waitFor(() => document.querySelector('[data-testid="calendar-empty"] p'));
    expect(textOf(hint)).toBe('근무 일정은 원장님이 정해요. 필요하면 원장님께 요청하세요.');
    expect(hint.querySelector('a')).toBeNull();

    api.getMyStores.mockResolvedValue([myStore('OWNER')]);
    await page('work', <WorkPage />);
    hint = await waitFor(() => document.querySelector('[data-testid="calendar-empty"] p'));
    expect(textOf(hint)).toContain('이 달 근무 일정이 없어요.');
    expect(hint.querySelector('a')!.getAttribute('href')).toBe('/stores/3/schedules');
    expect(textOf(hint.querySelector('a')!)).toBe('근무표에서 추가');
  });

  it('최근 기록이 없으면 빈 화면 (버튼 없음)', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE')]);
    await page('work', <WorkPage />);
    const empty = await waitFor(() => [...document.querySelectorAll('[data-testid="empty-state"]')]
      .find((el) => textOf(el).includes('최근 근무 기록이 없어요')));
    expect(empty.querySelector('a, button')).toBeNull();
  });
});

describe('만들기·가입 화면', () => {
  it('가입: 공통 헤더 + 승인 대기 안내', async () => {
    await render(<StoreJoinPage />, { path: '/stores/join' });
    expect(textOf(document.querySelector('h1')!)).toBe('초대 코드로 가입하기');
    expect(document.querySelector('h1')!.className).toContain('font-semibold');
    expect(textOf(document.querySelector('[data-testid="join-pending-notice"]')!)).toContain('승인할 때까지 내 일터에 승인 대기로 보여요');
    expect(document.querySelector('a[href="/stores"]')).not.toBeNull();
  });

  it('만들기: 공통 헤더 (종류에 따라 매장/학원)', async () => {
    await render(<StoreCreatePage />, { path: '/stores/new?for=academy' });
    expect(textOf(document.querySelector('h1')!)).toBe('학원 만들기');
    expect(document.querySelector('a[href="/stores"]')).not.toBeNull();
  });
});

const summary = (memberId: number, name: string, missing: number): MemberSummary => ({
  memberId, memberName: name, memberStatus: 'ACTIVE', scheduleCount: 12, workDayCount: 11, workMinutes: 2640,
  lateCount: 1, earlyLeaveCount: 0, absentCount: 1, missingClockOutCount: missing, unscheduledCount: 0,
  swapSentCount: 0, swapTakenCount: 1, swapCoveredCount: 1,
});

describe('근태 마감', () => {
  const data = { summaries: [summary(7, '김직원', 0), summary(8, '이직원', 2)] } as unknown as ClosingMonth;

  it('요약: md 미만이면 카드(이름 + 실근무, 보조 줄 횟수), 미퇴근이 있으면 강조', async () => {
    await render(<SummaryTable data={data} />);
    expect(document.querySelector('table')).toBeNull();
    const cards = [...document.querySelectorAll('[data-testid="closing-summary-card"]')];
    expect(cards).toHaveLength(2);
    expect(textOf(cards[0])).toContain('김직원44시간');
    expect(textOf(cards[0])).toContain('일정 12 · 출근일 11');
    expect(textOf(cards[0])).toContain('지각 1 · 조퇴 0 · 결근 1');
    expect(textOf(cards[0])).toContain('대타 보냄 0 / 받음 1(완료 1)');
    const missing = [...cards[1].querySelectorAll('span')].find((el) => textOf(el) === '미퇴근 2')!;
    expect(missing.className).toContain('text-destructive');
  });

  it('요약: md 이상이면 표', async () => {
    mockWidth(true);
    await render(<SummaryTable data={data} />);
    expect(document.querySelectorAll('[data-testid="closing-summary-row"]')).toHaveLength(2);
    expect(document.querySelector('[data-testid="closing-summary-cards"]')).toBeNull();
  });

  it('대타 내역 표는 가로 스크롤 그대로, 모바일에서만 "옆으로 밀어 보기" 안내와 오른쪽 그림자', async () => {
    await render(<SwapHistoryTable swaps={[]} />);
    expect(document.querySelector('table')).not.toBeNull();
    expect(textOf(document.querySelector('[data-testid="scroll-hint"]')!)).toBe('옆으로 밀어 보기 →');
    expect(document.querySelector('[data-testid="scroll-hint"]')!.className).toContain('md:hidden');
    const shadow = document.querySelector('[data-testid="scroll-shadow"]')!;
    expect(shadow.getAttribute('aria-hidden')).toBe('true');
    expect(shadow.className).toContain('md:hidden');
  });
});

describe('근무표: 시간대 보기 (데스크톱)', () => {
  // 12/16(수) 18:00 ~ 12/17 02:00 야간, 12/16은 근태 마감
  const editorFor = vi.fn((_target: unknown, trigger: React.ReactElement) => trigger);
  const timeView = (locked: string | null = null) => render(<WeekTimeView dates={DATES} board={board} today="2026-12-14"
    isLocked={(d) => d === locked} editorFor={editorFor} />);
  const blockIn = (date: string) => [...document.querySelectorAll('[data-testid="time-block"]')].filter((b) => b.getAttribute('data-column') === date);

  it('블록을 누르면 표와 같은 editorFor(수정), 빈 칸은 그 날짜로 "근무 추가"(직원 고름)', async () => {
    editorFor.mockClear();
    await timeView();
    expect(document.querySelector('[aria-label="김직원 12/15 (화) 09:00 ~ 13:00 · 휴게 30분 수정"]')).not.toBeNull();
    expect(editorFor).toHaveBeenCalledWith(expect.objectContaining({ mode: 'edit', schedule: board.schedules[0] }), expect.anything());
    expect(editorFor).toHaveBeenCalledWith({ mode: 'new', date: '2026-12-18', slot: '-10' }, expect.anything());
    expect(document.querySelector('[aria-label="12/18 (금) 10시 근무 추가"]')).not.toBeNull();
  });

  it('야간 근무는 시작한 날 24시까지 그리고 "익일 02:00", 다음 날 열에는 그리지 않는다', async () => {
    await timeView();
    const [night] = blockIn('2026-12-16');
    expect(textOf(night)).toContain('이직원');
    expect(textOf(night)).toContain('18:00 ~ 익일 02:00');
    expect(blockIn('2026-12-17')).toHaveLength(0);
    expect(document.querySelector('[data-testid="week-time-grid"]')!.getAttribute('data-end-hour')).toBe('24');
  });

  it('마감된 날은 표와 같이 막는다: 블록 비활성, 빈 칸 추가 없음, 머리에 자물쇠', async () => {
    editorFor.mockClear();
    await timeView('2026-12-16');
    const night = blockIn('2026-12-16')[0].querySelector('button')!;
    expect(night.disabled).toBe(true);
    expect(night.getAttribute('aria-label')).toBe('이직원 12/16 (수) 18:00 ~ 익일 02:00 · 휴게 30분 근태 마감됨');
    expect(editorFor).not.toHaveBeenCalledWith(expect.objectContaining({ date: '2026-12-16' }), expect.anything());
    expect(document.querySelector('[data-testid="time-grid-head"][data-column="2026-12-16"] [data-testid="day-locked"]')).not.toBeNull();
  });

  it('블록: 1줄 이름, 2줄 시간, 같은 직원은 같은 색. 셋 이상 겹치면 이름만 (시간은 title·aria-label)', async () => {
    const crowded = { ...board, rows: [...board.rows, { memberId: 3, name: '박직원', active: true }], schedules: [
      schedule(11, 1, '2026-12-18T09:00:00', '2026-12-18T13:00:00'),
      schedule(12, 2, '2026-12-18T10:00:00', '2026-12-18T14:00:00'),
      { ...schedule(13, 3, '2026-12-18T11:00:00', '2026-12-18T15:00:00'), memberName: '박직원' },
      schedule(14, 1, '2026-12-19T09:00:00', '2026-12-19T12:00:00'),
    ] };
    await render(<WeekTimeView dates={DATES} board={crowded} today="2026-12-14" isLocked={() => false} editorFor={editorFor} nowMin={600} />);
    const fri = blockIn('2026-12-18').map((b) => b.querySelector('button')!);
    expect(fri.map((b) => textOf(b.querySelector('[data-testid="block-name"]')!))).toEqual(['김직원', '이직원', '박직원']);
    expect(fri[0].querySelector('[data-testid="block-time"]')).toBeNull();
    expect(fri[0].getAttribute('title')).toBe('김직원 09:00 ~ 13:00');
    const [sat] = blockIn('2026-12-19').map((b) => b.querySelector('button')!);
    expect(textOf(sat.querySelector('[data-testid="block-time"]')!)).toBe('09:00 ~ 12:00');
    // 김직원은 금·토 모두 같은 색
    expect(sat.dataset.tone).toBe(fri[0].dataset.tone);
    expect(fri[1].dataset.tone).not.toBe(fri[0].dataset.tone);
  });

  it('블록 글자는 위쪽에 붙어(sticky) 긴 근무·야간 근무의 시작이 스크롤로 가려져도 이름이 보인다', async () => {
    await render(<WeekTimeView dates={DATES} board={board} today="2026-12-14" isLocked={(d) => d === '2026-12-15'} editorFor={editorFor} nowMin={600} />);
    for (const block of document.querySelectorAll('[data-testid="time-block"] button')) {
      // overflow-clip은 스크롤 영역을 만들지 않아 안쪽 sticky가 시간 칸 스크롤을 따라간다 (마감된 블록도 같음)
      expect(block.className).toContain('overflow-clip');
      expect(block.className).not.toContain('overflow-hidden');
      expect(block.querySelector('[data-testid="block-text"]')!.className).toContain('sticky top-0');
    }
  });

  it('처음 스크롤: 이번 주는 지금 시각 1시간 전, 다른 주는 가장 이른 일정 1시간 전', async () => {
    await render(<WeekTimeView dates={DATES} board={board} today="2026-12-14" isLocked={() => false} editorFor={editorFor} nowMin={14 * 60} />);
    expect(document.querySelector('[data-testid="time-grid-body"]')!.getAttribute('data-scroll-to')).toBe(String(13 * 60));
    await render(<WeekTimeView dates={DATES} board={board} today="2027-01-04" isLocked={() => false} editorFor={editorFor} nowMin={14 * 60} />);
    expect(document.querySelector('[data-testid="time-grid-body"]')!.getAttribute('data-scroll-to')).toBe(String(8 * 60));
  });

  it('직원별 표: 날짜·주간 합계 머리와 근무 칩은 칸 가운데, 직원 이름 열은 왼쪽', async () => {
    mockWidth(true);
    await render(<WeekView dates={DATES} board={board} today="2026-12-14" isLocked={() => false} editorFor={editorFor} />);
    const days = [...document.querySelectorAll('[data-testid="week-table-day"]')];
    expect(days).toHaveLength(7);
    for (const th of days) {
      expect(th.className).toContain('text-center');
      expect(th.querySelector('span')!.className).toContain('justify-center');
    }
    expect(document.querySelector('[data-testid="week-table-total"]')!.className).toContain('text-center');
    expect(document.querySelector('thead th')!.className).toContain('text-left');
    const chip = document.querySelector('[aria-label="김직원 12/15 (화) 09:00 ~ 13:00 · 휴게 30분 수정"]')!;
    expect(chip.className).toContain('items-center');
    expect(chip.className).toContain('text-center');
  });

  it('WeekView: 넓으면 view에 따라 표/시간대, 좁으면 늘 요일 카드', async () => {
    mockWidth(true);
    await render(<WeekView dates={DATES} board={board} today="2026-12-14" isLocked={() => false} editorFor={editorFor} view="time" />);
    expect(document.querySelector('[data-testid="week-time-grid"]')).not.toBeNull();
    await render(<WeekView dates={DATES} board={board} today="2026-12-14" isLocked={() => false} editorFor={editorFor} />);
    expect(document.querySelector('[data-testid="week-table"]')).not.toBeNull();
    mockWidth(false);
    await render(<WeekView dates={DATES} board={board} today="2026-12-14" isLocked={() => false} editorFor={editorFor} view="time" />);
    expect(document.querySelector('[data-testid="week-cards"]')).not.toBeNull();
  });
});

describe('근무표: ?view= 전환', () => {
  function Search() {
    return <output data-testid="search">{useLocation().search}</output>;
  }
  const open = async (query: string) => {
    api.getMembers.mockResolvedValue([{ memberId: 1, userId: 2, name: '김직원', role: 'EMPLOYEE', status: 'ACTIVE' }]);
    await render(<><Routes><Route path="/stores/:storeId/schedules" element={<SchedulePage />} /></Routes><Search /></>,
      { path: `/stores/3/schedules${query}` });
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
  };
  const pressed = () => document.querySelector('[role="group"][aria-label="근무표 보기"] [aria-pressed="true"]')?.getAttribute('data-view');

  it('기본은 직원별(표), ?view=time이면 시간대, 모르는 값이면 직원별', async () => {
    mockWidth(true);
    await open('');
    expect(pressed()).toBe('staff');
    expect(document.querySelector('[data-testid="week-table"]')).not.toBeNull();

    await open('?view=time');
    expect(pressed()).toBe('time');
    expect(document.querySelector('[data-testid="week-time-grid"]')).not.toBeNull();

    await open('?view=nope');
    expect(pressed()).toBe('staff');
    expect(document.querySelector('[data-testid="week-table"]')).not.toBeNull();
  });

  it('전환하면 주소에 남고, 직원별로 돌아오면 ?view=를 지운다', async () => {
    mockWidth(true);
    await open('');
    await click(document.querySelector('[data-view="time"]')!);
    expect(textOf(document.querySelector('[data-testid="search"]')!)).toBe('?view=time');
    expect(document.querySelector('[data-testid="week-time-grid"]')).not.toBeNull();
    await click(document.querySelector('[data-view="staff"]')!);
    expect(textOf(document.querySelector('[data-testid="search"]')!)).toBe('');
  });

  it('모바일(md 미만)은 보기 전환을 숨기고 요일 카드', async () => {
    mockWidth(false);
    await open('?view=time');
    expect(document.querySelector('[aria-label="근무표 보기"]')).toBeNull();
    expect(document.querySelector('[data-testid="week-cards"]')).not.toBeNull();
  });
});

describe('근무표: 목록 끝에서 다음 주 이어 붙이기', () => {
  // 지금 2026-12-28(월). 이 주는 12월(목요일 12/31 기준)이라 처음 범위는 11/30 ~ 1/3, 1/4 주부터는 한 주씩 불러온다
  let observers: { cb: IntersectionObserverCallback; el: Element | null; alive: boolean }[] = [];
  class FakeObserver {
    entry: { cb: IntersectionObserverCallback; el: Element | null; alive: boolean };
    constructor(cb: IntersectionObserverCallback) {
      this.entry = { cb, el: null, alive: true };
      observers.push(this.entry);
    }
    observe(el: Element) { this.entry.el = el; }
    disconnect() { this.entry.alive = false; }
  }
  /** 센티널이 화면에 들어온다 (지금 살아 있는 관찰자에게) */
  const showSentinel = async () => {
    await act(async () => {
      for (const o of observers.filter((x) => x.alive && x.el?.getAttribute('data-testid') === 'week-sentinel')) {
        o.cb([{ isIntersecting: true } as IntersectionObserverEntry], {} as IntersectionObserver);
      }
    });
  };
  const weekRequests = (from: string) => api.getSchedules.mock.calls.filter((c) => c[1] === from).length;
  const weeks = () => [...document.querySelectorAll('[data-testid="board-week"]')].map((w) => w.getAttribute('data-week'));
  const open = async () => {
    api.getMembers.mockResolvedValue([{ memberId: 1, userId: 2, name: '김직원', role: 'EMPLOYEE', status: 'ACTIVE' }]);
    await render(<Routes><Route path="/stores/:storeId/schedules" element={<SchedulePage />} /></Routes>, { path: '/stores/3/schedules' });
    await waitFor(() => document.querySelector('[data-testid="week-sentinel"]'));
  };

  beforeEach(() => {
    observers = [];
    vi.stubGlobal('IntersectionObserver', FakeObserver);
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date('2026-12-28T03:00:00Z'));
  });
  afterEach(() => vi.useRealTimers());

  it('센티널이 보이면 다음 주를 한 번만 요청해 이어 붙이고, 불러오는 중엔 한 주짜리 자리, 다 되면 알림', async () => {
    let resolve!: (v: Schedule[]) => void;
    api.getSchedules.mockImplementation((_id: number, from: string) =>
      (from === '2027-01-04' ? new Promise<Schedule[]>((r) => { resolve = r; }) : Promise.resolve([])));
    await open();
    expect(weeks()).toEqual(['2026-12-28']);

    await showSentinel();
    await showSentinel();
    expect(weekRequests('2027-01-04')).toBe(1);
    expect(api.getSchedules).toHaveBeenCalledWith(3, '2027-01-04', '2027-01-10');
    expect(document.querySelector('[data-testid="week-loading"]')).not.toBeNull();

    await act(async () => resolve([]));
    await waitFor(() => weeks().length === 2);
    expect(weeks()).toEqual(['2026-12-28', '2027-01-04']);
    expect(document.querySelector('[data-testid="week-loading"]')).toBeNull();
    expect(textOf(document.querySelector('[data-testid="week-announce"]')!)).toBe('1/4 주를 불러왔어요');
    // 주마다 소제목, 머리 큰 제목은 펼친 전체 범위
    expect([...document.querySelectorAll('[data-testid="week-range"]')].map((h) => textOf(h)))
      .toEqual(['12/28 (월) ~ 1/3 (일)', '1/4 (월) ~ 1/10 (일)']);
    expect(textOf(document.querySelector('[data-testid="board-range"] .hidden')!)).toBe('12/28 (월) ~ 1/10 (일)');
  });

  it('자동은 8주까지, 그 뒤엔 "다음 주 더 보기" 버튼', async () => {
    api.getSchedules.mockResolvedValue([]);
    await open();
    for (let i = 0; i < 10; i++) {
      await showSentinel();
      await waitFor(() => !document.querySelector('[data-testid="week-loading"]'));
    }
    expect(weeks()).toHaveLength(8);
    expect(document.querySelector('[data-testid="week-sentinel"]')).toBeNull();
    const more = document.querySelector<HTMLButtonElement>('[data-testid="load-more-week"]')!;
    expect(textOf(more)).toBe('다음 주 더 보기');
    await click(more);
    await waitFor(() => weeks().length === 9);
  });

  it('"이번 주"를 누르면 1주로 접고, 다시 펼칠 때 이미 받은 주는 다시 요청하지 않는다', async () => {
    api.getSchedules.mockResolvedValue([]);
    await open();
    await showSentinel();
    await waitFor(() => weeks().length === 2);
    await click([...document.querySelectorAll('button')].find((b) => textOf(b) === '이번 주')!);
    expect(weeks()).toEqual(['2026-12-28']);

    await showSentinel();
    await waitFor(() => weeks().length === 2);
    expect(weekRequests('2027-01-04')).toBe(1);
  });

  it('마감된 주도 이어 붙이되 자물쇠와 수정 막기는 그대로', async () => {
    api.getSchedules.mockResolvedValue([]);
    api.getClosedPeriodsBetween.mockImplementation((_id: number, from: string) => Promise.resolve(from === '2027-01-04'
      ? [{ yearMonth: '2027-01', periodStart: '2027-01-01', periodEnd: '2027-01-31', closedAt: '2027-02-01T10:00:00' }]
      : []));
    await open();
    await showSentinel();
    await waitFor(() => weeks().length === 2);
    const added = document.querySelector('[data-testid="board-week"][data-week="2027-01-04"]')!;
    expect(added.querySelectorAll('[data-testid="day-locked"]').length).toBeGreaterThan(0);
    expect(added.querySelector('[aria-label$="근무 추가"]')).toBeNull();
  });
});
