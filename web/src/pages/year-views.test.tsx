// @vitest-environment jsdom
import { act, StrictMode } from 'react';
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AcademyClass, AcademyYearSummary } from '@/api/academy';
import type { HolidayYear } from '@/api/holidays';
import type { ScheduleYearSummary } from '@/api/schedule';
import type { MyStore, StoreRole, StoreType } from '@/api/store';
import ClassesPage from '@/pages/ClassesPage';
import MyClassesPage from '@/pages/MyClassesPage';
import SchedulePage from '@/pages/SchedulePage';
import WorkPage from '@/pages/WorkPage';
import { button, cleanup, click, render, textOf, waitFor } from '@/test/dom';

// 연간 보기: 근무표(?view=year), 내 근무(연간 탭), 학원 수업(?view=year). 오늘 = 2026-12-24

const api = vi.hoisted(() => ({
  getMyStores: vi.fn(), getMembers: vi.fn(), getHolidays: vi.fn(),
  getScheduleYearSummary: vi.fn(), getMyScheduleYearSummary: vi.fn(), getSchedules: vi.fn(), getMySchedules: vi.fn(),
  getClosedPeriodsBetween: vi.fn(), getMyRecords: vi.fn(),
  getAcademyYearSummary: vi.fn(), getMyAcademyYearSummary: vi.fn(), getClasses: vi.fn(), getMyClasses: vi.fn(),
  getStudents: vi.fn(), getAcademyHolidays: vi.fn(), getTodayBoard: vi.fn(),
}));
const media = vi.hoisted(() => ({ desktop: true }));
vi.mock('@/api/holidays', () => ({ getHolidays: api.getHolidays }));
vi.mock('@/api/store', async (o) => ({ ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores, getMembers: api.getMembers }));
vi.mock('@/api/schedule', async (o) => ({
  ...(await o<typeof import('@/api/schedule')>()), getScheduleYearSummary: api.getScheduleYearSummary,
  getMyScheduleYearSummary: api.getMyScheduleYearSummary, getSchedules: api.getSchedules, getMySchedules: api.getMySchedules,
}));
vi.mock('@/api/closing', async (o) => ({ ...(await o<typeof import('@/api/closing')>()), getClosedPeriodsBetween: api.getClosedPeriodsBetween }));
vi.mock('@/api/attendance', async (o) => ({ ...(await o<typeof import('@/api/attendance')>()), getMyRecords: api.getMyRecords }));
vi.mock('@/api/academy', async (o) => ({
  ...(await o<typeof import('@/api/academy')>()), getAcademyYearSummary: api.getAcademyYearSummary,
  getMyAcademyYearSummary: api.getMyAcademyYearSummary, getClasses: api.getClasses, getMyClasses: api.getMyClasses,
  getStudents: api.getStudents, getHolidays: api.getAcademyHolidays,
}));
vi.mock('@/api/studentAttendance', async (o) => ({ ...(await o<typeof import('@/api/studentAttendance')>()), getTodayBoard: api.getTodayBoard }));
vi.mock('@/lib/currentUser', async (o) => ({
  ...(await o<typeof import('@/lib/currentUser')>()),
  useCurrentUser: () => ({ userId: 1, name: '사장', email: 'a@b.c', emailVerified: true }),
}));
vi.mock('@/lib/useMediaQuery', async (o) => ({ ...(await o<typeof import('@/lib/useMediaQuery')>()), useMediaQuery: () => media.desktop }));
// 내 근무: 연간 탭만 본다
vi.mock('@/components/attendance/work-calendar', () => ({ WorkCalendar: () => null }));
vi.mock('@/components/attendance/today-card', () => ({ TodayCard: () => null }));
vi.mock('@/components/attendance/reward-progress-card', () => ({ RewardProgressCard: () => null }));
vi.mock('@/components/payroll/my-payroll-card', () => ({ MyPayrollCard: () => null }));
vi.mock('@/components/schedule/swap-panels', () => ({
  OpenSwapsBadge: () => null, MySwapHistory: () => null, MyShiftSwapActions: () => null, ShiftDescription: () => null,
}));

const myStore = (role: StoreRole, type: StoreType = 'STORE'): MyStore => ({
  storeId: 3, name: '한빛', type, role, status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
});
const holidays = (year: number): HolidayYear => ({
  year, lastDataYear: 2027,
  holidays: year === 2026
    ? [{ date: '2026-10-05', name: '대체공휴일(개천절)', substitute: true }, { date: '2026-12-25', name: '기독탄신일', substitute: false }]
    : year === 2027 ? [{ date: '2027-01-01', name: '신정', substitute: false }] : [],
});
const summary = (year: number, days: ScheduleYearSummary['days'] = [], closedMonths: number[] = []): ScheduleYearSummary =>
  ({ year, storeFirstYear: 2025, days, closedMonths });
const STORE_DAYS = [
  { date: '2026-10-05', shiftCount: 3, memberCount: 3, minutes: 1440 },
  { date: '2026-12-21', shiftCount: 1, memberCount: 1, minutes: 480 },
  { date: '2026-12-25', shiftCount: 2, memberCount: 2, minutes: 960 },
];

function Search() {
  return <output data-testid="search">{useLocation().search}</output>;
}
const search = () => document.querySelector('[data-testid="search"]')!.textContent;
const open = (section: string, element: React.ReactNode, query = '') => render(
  <><Routes><Route path={`/stores/:storeId/${section}`} element={element} /></Routes><Search /></>,
  { path: `/stores/3/${section}${query}` },
);
const day = (date: string) => document.querySelector<HTMLElement>(`[data-testid="year-day"][data-date="${date}"]`)!;
const yearTitle = () => textOf(document.querySelector('[data-testid="year-title"]')!);
const nextYear = () => document.querySelector<HTMLButtonElement>('[aria-label="다음 해"]')!;
const prevYear = () => document.querySelector<HTMLButtonElement>('[aria-label="이전 해"]')!;
const choose = (select: HTMLSelectElement, value: string) => act(async () => {
  select.value = value;
  select.dispatchEvent(new Event('change', { bubbles: true }));
});
const yearGrid = () => waitFor(() => document.querySelector('[data-testid="year-grid"]'));

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'], shouldAdvanceTime: true });
  vi.setSystemTime(new Date('2026-12-24T03:00:00Z'));
  media.desktop = true;
  api.getMyStores.mockResolvedValue([myStore('OWNER')]);
  api.getMembers.mockResolvedValue([
    { memberId: 11, userId: 2, name: '김직원', role: 'EMPLOYEE', status: 'ACTIVE' },
    { memberId: 12, userId: 3, name: '이직원', role: 'EMPLOYEE', status: 'ACTIVE' },
  ]);
  api.getHolidays.mockImplementation((year: number) => Promise.resolve(holidays(year)));
  api.getScheduleYearSummary.mockImplementation((_s: number, year: number, memberId?: number | null) =>
    Promise.resolve(summary(year, memberId ? STORE_DAYS.slice(1).map((d) => ({ ...d, memberCount: 1 })) : STORE_DAYS, [1, 2])));
  api.getMyScheduleYearSummary.mockImplementation((_s: number, year: number) => Promise.resolve(summary(year, [STORE_DAYS[2]])));
  api.getSchedules.mockResolvedValue([]);
  api.getMySchedules.mockResolvedValue([]);
  api.getClosedPeriodsBetween.mockResolvedValue([]);
  api.getMyRecords.mockResolvedValue([]);
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.clearAllMocks();
});

describe('근무표 연간 보기 (?view=year)', () => {
  it('?view=year면 공휴일 표시된 1~12월 달력, 모르는 값이면 직원별', async () => {
    await open('schedules', <SchedulePage />, '?view=year&year=2026');
    await yearGrid();
    expect(yearTitle()).toBe('2026년');
    expect(document.querySelector('[role="group"][aria-label="근무표 보기"] [aria-pressed="true"]')?.getAttribute('data-view')).toBe('year');
    expect(day('2026-12-25').getAttribute('title')).toBe('기독탄신일');
    expect(day('2026-10-05').dataset.level).toBe('high');
    expect(day('2026-12-25').dataset.level).toBe('low');
    expect(document.querySelectorAll('[data-testid="year-month-lock"]')).toHaveLength(2);
    expect(api.getScheduleYearSummary).toHaveBeenCalledWith(3, 2026, null);

    await open('schedules', <SchedulePage />, '?view=nope');
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
    expect(document.querySelector('[data-testid="year-grid"]')).toBeNull();
  });

  it('연도 이동: ▶는 공휴일 데이터 마지막 해(2027)까지, ◀는 매장을 만든 해(2025)까지. 범위 밖 주소는 끝으로', async () => {
    await open('schedules', <SchedulePage />, '?view=year');
    await yearGrid();
    expect(yearTitle()).toBe('2026년');
    await click(nextYear());
    await waitFor(() => yearTitle() === '2027년' && document.querySelector('[data-testid="year-grid"]'));
    expect(search()).toContain('year=2027');
    expect(nextYear().disabled).toBe(true);
    expect(textOf(document.querySelector('[data-testid="calendar-today"]')!)).toBe('올해');
    await click(document.querySelector('[data-testid="calendar-today"]')!);
    await waitFor(() => yearTitle() === '2026년');

    await open('schedules', <SchedulePage />, '?view=year&year=2030');
    await waitFor(() => search()?.includes('year=2027') && yearTitle() === '2027년');
    await open('schedules', <SchedulePage />, '?view=year&year=2025');
    await yearGrid();
    expect(prevYear().disabled).toBe(true);
    // 공휴일 데이터가 없는 해는 한 줄 안내
    expect(document.querySelector('[data-testid="no-holiday-data"]')).not.toBeNull();
  });

  it('직원을 고르면 그 직원 근무일만 칠하고 "올해 공휴일 근무 N일"', async () => {
    await open('schedules', <SchedulePage />, '?view=year');
    await yearGrid();
    expect(document.querySelector('[data-testid="holiday-work-summary"]')).toBeNull();
    const select = document.querySelector<HTMLSelectElement>('#year-member-filter')!;
    await waitFor(() => select.options.length === 3);
    await choose(select, '11');
    await waitFor(() => document.querySelector('[data-testid="holiday-work-summary"]'));
    expect(api.getScheduleYearSummary).toHaveBeenLastCalledWith(3, 2026, 11);
    expect(textOf(document.querySelector('[data-testid="holiday-work-summary"]')!)).toBe('김직원 · 올해 공휴일 근무 1일');
    expect(day('2026-10-05').dataset.level).toBe('none');
    expect(document.querySelector('[data-testid="year-day-count"]')).toBeNull();
  });

  it('날짜를 누르면 그 주 직원별 보기, 월 이름을 누르면 그 달 범위', async () => {
    await open('schedules', <SchedulePage />, '?view=year');
    await yearGrid();
    await click(day('2026-10-07'));
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
    expect(textOf(document.querySelector('[data-testid="board-range"]')!)).toContain('10/5');
    expect(api.getSchedules).toHaveBeenCalledWith(3, '2026-09-28', '2026-11-01');
    // 넘겨받은 ?week는 한 번 쓰고 지운다
    await waitFor(() => search() === '');

    await open('schedules', <SchedulePage />, '?view=year');
    await yearGrid();
    await click(document.querySelector('[data-month="2026-11"] [data-testid="year-month-title"]')!);
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
    // 11월 범위: 11/2 주 ~ 11/23 주 4주 (10/26 주는 목요일이 10월, 11/30 주는 12월)
    await waitFor(() => document.querySelectorAll('[data-testid="board-week"]').length === 4);
    expect([...document.querySelectorAll('[data-testid="board-week"]')].map((w) => w.getAttribute('data-week')))
      .toEqual(['2026-11-02', '2026-11-09', '2026-11-16', '2026-11-23']);
  });

  it('모바일: 보기 전환은 숨긴 그대로, 머리 아래 "연간 보기" 버튼으로 열고 "주간 근무표로" 돌아온다', async () => {
    media.desktop = false;
    await open('schedules', <SchedulePage />);
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
    expect(document.querySelector('[aria-label="근무표 보기"]')).toBeNull();
    await click(document.querySelector('[data-testid="open-year-view"]')!);
    await yearGrid();
    expect(search()).toBe('?view=year');
    expect(document.querySelector('[aria-label="근무표 보기"]')).toBeNull();
    await click(button('주간 근무표로')!);
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
    expect(search()).toBe('');
  });
});

describe('내 근무 연간 (본인 것만)', () => {
  it('직원은 연간 탭에서 본인 요약만 부르고 공휴일 근무를 센다', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE')]);
    await open('work', <WorkPage />);
    await click(await waitFor(() => [...document.querySelectorAll('[role="tab"]')].find((t) => textOf(t) === '연간')));
    await yearGrid();
    expect(api.getMyScheduleYearSummary).toHaveBeenCalledWith(3, 2026);
    expect(api.getScheduleYearSummary).not.toHaveBeenCalled();
    expect(day('2026-12-25').dataset.level).toBe('low');
    expect(textOf(document.querySelector('[data-testid="holiday-work-summary"]')!)).toBe('올해 공휴일 근무 1일');
    expect(document.querySelector('[data-testid="my-lessons-year-link"]')).toBeNull();
  });

  it('학원 강사는 근무 일정만 보고 "내 수업 연간 보기" 링크', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE', 'ACADEMY')]);
    await open('work', <WorkPage />);
    await click(await waitFor(() => [...document.querySelectorAll('[role="tab"]')].find((t) => textOf(t) === '연간')));
    await yearGrid();
    const link = document.querySelector('[data-testid="my-lessons-year-link"]')!;
    expect(link.getAttribute('href')).toBe('/stores/3/my-classes?view=year');
    expect(api.getMyAcademyYearSummary).not.toHaveBeenCalled();
  });
});

describe('학원 수업 연간 (?view=year)', () => {
  const academyClass = (classId: number, name: string, teacherMemberId: number | null, teacherName: string | null) => ({
    classId, name, teacherMemberId, teacherName, active: true, schedules: [], students: [],
  } as unknown as AcademyClass);
  const academySummary = (year: number): AcademyYearSummary => ({
    year, storeFirstYear: 2026,
    days: [{ date: '2026-12-21', sessionCount: 2 }],
    closures: [
      { date: '2026-12-23', scope: 'ACADEMY', classId: null, className: null, reason: '방학' },
      { date: '2026-12-22', scope: 'CLASS', classId: 1, className: 'A반', reason: null },
    ],
  });

  beforeEach(() => {
    api.getClasses.mockResolvedValue([academyClass(1, 'A반', 21, '박강사'), academyClass(2, 'B반', null, null)]);
    api.getMyClasses.mockResolvedValue([academyClass(1, 'A반', 21, '박강사')]);
    api.getStudents.mockResolvedValue([]);
    api.getAcademyHolidays.mockResolvedValue([]);
    api.getTodayBoard.mockReturnValue(new Promise(() => {}));
    api.getAcademyYearSummary.mockImplementation((_s: number, year: number) => Promise.resolve(academySummary(year)));
    api.getMyAcademyYearSummary.mockImplementation((_s: number, year: number) => Promise.resolve(academySummary(year)));
  });

  it('원장: 수업 있는 날 점, 휴원 빗금·휴강 표시, 강사 필터, 날짜를 누르면 휴원·휴강 등록으로', async () => {
    api.getMyStores.mockResolvedValue([myStore('OWNER', 'ACADEMY')]);
    await open('classes', <ClassesPage />, '?view=year');
    await yearGrid();
    expect(day('2026-12-21').querySelector('[data-testid="year-day-dot"]')).not.toBeNull();
    expect(day('2026-12-23').dataset.closure).toBe('academy');
    expect(day('2026-12-22').dataset.closure).toBe('class');
    expect(textOf(document.querySelector('[data-month="2026-12"] [data-testid="year-month-notes"]')!))
      .toContain('12/22 A반 휴강');
    // ◀는 학원을 만든 해(2026)에서 막힌다
    expect(prevYear().disabled).toBe(true);

    const select = document.querySelector<HTMLSelectElement>('#year-teacher-filter')!;
    expect([...select.options].map((o) => o.textContent)).toEqual(['전체', '박강사']);
    await choose(select, '21');
    await waitFor(() => api.getAcademyYearSummary.mock.calls.some((c) => c[2] === 21));

    await click(day('2026-12-23'));
    expect(document.activeElement?.id).toBe('holiday-date');
  });

  it('강사: 내 수업 연간은 본인 수업만 (필터 없음)', async () => {
    api.getMyStores.mockResolvedValue([myStore('EMPLOYEE', 'ACADEMY')]);
    await open('my-classes', <MyClassesPage />, '?view=year');
    await yearGrid();
    expect(api.getMyAcademyYearSummary).toHaveBeenCalledWith(3, 2026);
    expect(api.getAcademyYearSummary).not.toHaveBeenCalled();
    expect(document.querySelector('#year-teacher-filter')).toBeNull();
    expect(day('2026-12-21').tagName).toBe('SPAN');
  });
});

// 화면 확인 중 근무표 첫 진입에 일정 요청이 2번 보였다: 개발 모드 StrictMode가 effect를 한 번 더 돌린 것이고,
// StrictMode가 없는 운영 빌드에서는 1번이다 (main.tsx가 StrictMode로 감싸지만 운영 빌드에서는 두 번 돌리지 않는다)
describe('근무표 첫 진입 일정 요청 수', () => {
  const settle = () => act(async () => { await new Promise((r) => setTimeout(r, 50)); });

  it('운영(StrictMode 없음)에서는 1번', async () => {
    await open('schedules', <SchedulePage />);
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
    await settle();
    expect(api.getSchedules).toHaveBeenCalledTimes(1);
  });

  it('개발 모드 StrictMode에서만 2번 (effect를 일부러 한 번 더 돌림)', async () => {
    await open('schedules', <StrictMode><SchedulePage /></StrictMode>);
    await waitFor(() => document.querySelector('[data-testid="board-weeks"]'));
    await settle();
    expect(api.getSchedules).toHaveBeenCalledTimes(2);
  });
});
