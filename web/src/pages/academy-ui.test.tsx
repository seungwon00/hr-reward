// @vitest-environment jsdom
import { act } from 'react';
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AcademyClass, Student } from '@/api/academy';
import type { Coupon } from '@/api/coupon';
import type { MyStore, StoreRole } from '@/api/store';
import { ClosingSummaryTable } from '@/components/academy/student-closing-panel';
import { settingsSections } from '@/components/store/settings-sections';
import AcademyPointsPage from '@/pages/AcademyPointsPage';
import ClassesPage from '@/pages/ClassesPage';
import MyClassesPage from '@/pages/MyClassesPage';
import StudentsPage from '@/pages/StudentsPage';
import { button, cleanup, click, render, textOf, type, waitFor } from '@/test/dom';
import { markup } from '@/test/markup';

// 학원 화면 공통 틀 (설계 ui-refresh 12장 PR 3c): 헤더, 빈 화면(권한별), 포인트·쿠폰 탭(?tab=), 학생 화면 좌우·시트,
// 설정 순서, 모바일 카드

const api = vi.hoisted(() => ({
  getMyStores: vi.fn(), getMembers: vi.fn(),
  searchCoupons: vi.fn(), redeemCoupon: vi.fn(),
  getStudentBalances: vi.fn(), getExchangeItems: vi.fn(), getRewardRules: vi.fn(), getStudentClosings: vi.fn(),
  getStudents: vi.fn(), getClasses: vi.fn(), getStudentGroups: vi.fn(), getAcademySettings: vi.fn(), getStudent: vi.fn(),
  getPurgePending: vi.fn(), getMyClasses: vi.fn(), getStudentMonth: vi.fn(), getTodayBoard: vi.fn(),
}));
const media = vi.hoisted(() => ({ desktop: true }));
vi.mock('@/api/store', async (o) => ({ ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores, getMembers: api.getMembers }));
vi.mock('@/api/coupon', async (o) => ({ ...(await o<typeof import('@/api/coupon')>()), searchCoupons: api.searchCoupons, redeemCoupon: api.redeemCoupon }));
vi.mock('@/api/studentPoints', async (o) => ({
  ...(await o<typeof import('@/api/studentPoints')>()), getStudentBalances: api.getStudentBalances,
  getExchangeItems: api.getExchangeItems, getRewardRules: api.getRewardRules, getStudentClosings: api.getStudentClosings,
}));
vi.mock('@/api/academy', async (o) => ({
  ...(await o<typeof import('@/api/academy')>()), getStudents: api.getStudents, getClasses: api.getClasses,
  getStudentGroups: api.getStudentGroups, getAcademySettings: api.getAcademySettings, getStudent: api.getStudent,
  getPurgePending: api.getPurgePending, getMyClasses: api.getMyClasses,
}));
vi.mock('@/api/studentAttendance', async (o) => ({
  ...(await o<typeof import('@/api/studentAttendance')>()), getStudentMonth: api.getStudentMonth, getTodayBoard: api.getTodayBoard,
}));
vi.mock('@/lib/currentUser', async (o) => ({
  ...(await o<typeof import('@/lib/currentUser')>()),
  useCurrentUser: () => ({ userId: 1, name: '원장', email: 'a@b.c', emailVerified: true }),
}));
vi.mock('@/lib/useMediaQuery', async (o) => ({
  ...(await o<typeof import('@/lib/useMediaQuery')>()), useMediaQuery: () => media.desktop,
}));

const academy = (role: StoreRole): MyStore => ({
  storeId: 1, name: '해솔 학원', type: 'ACADEMY', role, status: 'ACTIVE', pendingCount: 0, memberCount: 3, availableCouponCount: 0,
});
const student = (studentId: number, name: string): Student => ({
  studentId, name, grade: 'E3', status: 'ACTIVE', pinIssuedAt: null, leftAt: null, purgeAfter: null, classes: [],
  group: null, birthDate: null, age: null,
} as unknown as Student);
const studentCoupon: Coupon = {
  couponId: 7, memberId: null, memberName: null, studentId: 31, studentName: '김민준', templateId: 1, code: 'ABCDE23456',
  name: '과자 1봉', description: null, iconKey: null, source: 'EXCHANGE', reason: null, status: 'AVAILABLE',
  issuedAt: '2030-01-05T10:00:00', expiresAt: '2030-02-05T00:00:00', lastValidDate: '2030-02-04', daysLeft: 20,
  issuedByName: '원장', usedAt: null, usedByName: null, cancelledAt: null, cancelledByName: null, cancelReason: null,
};

/** 지금 주소의 ?tab= (탭 전환이 URL에 남는지) */
function Search() {
  return <output data-testid="search">{useLocation().search}</output>;
}
const page = (path: string, element: React.ReactNode, route: string) => render(
  <><Routes><Route path={route} element={element} /></Routes><Search /></>, { path },
);
const search = () => document.querySelector('[data-testid="search"]')!.textContent;
const tab = (label: string) => [...document.querySelectorAll<HTMLButtonElement>('[role="tab"]')].find((t) => textOf(t) === label)!;
const h1 = () => textOf(document.querySelector('h1')!);

beforeEach(() => {
  media.desktop = true;
  api.getMyStores.mockResolvedValue([academy('OWNER')]);
  api.getMembers.mockResolvedValue([]);
  api.searchCoupons.mockResolvedValue({ items: [studentCoupon], page: 0, size: 20, totalElements: 3, totalPages: 1 });
  api.getStudentBalances.mockResolvedValue([
    { studentId: 31, name: '김민준', grade: 'E3', balance: 120 }, { studentId: 32, name: '박서연', grade: 'E1', balance: 0 },
  ]);
  api.getExchangeItems.mockResolvedValue([
    { itemId: 1, templateId: 1, name: '과자', description: null, iconKey: null, validDays: 30, price: 50, active: true, available: true },
    { itemId: 2, templateId: 2, name: '음료', description: null, iconKey: null, validDays: 30, price: 80, active: false, available: false },
  ]);
  api.getRewardRules.mockResolvedValue([]);
  api.getStudentClosings.mockResolvedValue([]);
  api.getStudents.mockResolvedValue([]);
  api.getClasses.mockResolvedValue([]);
  api.getStudentGroups.mockResolvedValue([]);
  api.getAcademySettings.mockResolvedValue({ recommendSixDigitPin: false });
  api.getPurgePending.mockResolvedValue({ count: 0 });
  api.getMyClasses.mockResolvedValue([]);
  api.getTodayBoard.mockResolvedValue({ date: '2030-01-07', sessions: [] });
  api.getStudentMonth.mockResolvedValue({ studentId: 31, name: '김민준', month: '2030-01', sessions: [], visits: [], holidays: [] });
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe('포인트·쿠폰: 탭(?tab=)과 숫자 요약', () => {
  const points = (path = '/stores/1/points') => page(path, <AcademyPointsPage />, '/stores/:storeId/points');

  it('헤더는 화면 이름 + 한 줄 설명, 숫자 요약은 학생 수 / 사용 대기 쿠폰(학생 교환 쿠폰 중 사용 가능) / 켜진 교환 상품', async () => {
    await points();
    await waitFor(() => document.querySelectorAll('[data-testid="stat"]').length === 3);

    expect(h1()).toBe('포인트·쿠폰');
    expect([...document.querySelectorAll('[data-testid="stat"]')].map(textOf)).toEqual(['학생2명', '사용 대기 쿠폰3장', '켜진 교환 상품1개']);
    expect(api.searchCoupons).toHaveBeenCalledWith(1, { status: 'AVAILABLE', recipient: 'STUDENT', size: 1 });
  });

  it('탭 5개: 매일 쓰는 것 먼저(쿠폰 사용 처리 → 학생 포인트), 설정은 뒤에. 기본은 쿠폰 사용 처리, 모르는 값이면 첫 탭', async () => {
    await points();
    await waitFor(() => tab('쿠폰 사용 처리'));
    expect([...document.querySelectorAll('[role="tab"]')].map(textOf))
      .toEqual(['쿠폰 사용 처리', '학생 포인트', '포인트 규칙', '교환 상품', '월 마감']);
    expect(tab('쿠폰 사용 처리').getAttribute('aria-selected')).toBe('true');
    expect(document.body.textContent).not.toContain('보상 규칙');

    await click(tab('포인트 규칙'));
    expect(search()).toBe('?tab=rules');
    expect(tab('포인트 규칙').getAttribute('aria-selected')).toBe('true');
    await waitFor(() => document.querySelector('[data-testid="empty-state"]')?.textContent?.includes('포인트 규칙을 먼저 만들어요'));

    // 방향키로도 옮긴다
    await act(async () => { tab('포인트 규칙').dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true })); });
    expect(search()).toBe('?tab=items');
    await click(tab('쿠폰 사용 처리'));
    expect(search()).toBe('');

    await points('/stores/1/points?tab=nope');
    await waitFor(() => tab('쿠폰 사용 처리'));
    expect(tab('쿠폰 사용 처리').getAttribute('aria-selected')).toBe('true');
  });

  it.each([
    ['students', '학생 포인트'], ['coupons', '쿠폰 사용 처리'], ['rules', '포인트 규칙'], ['items', '교환 상품'], ['closing', '월 마감'],
  ])('예전 ?tab=%s 주소는 그대로 %s 탭을 연다', async (key, label) => {
    await points(`/stores/1/points?tab=${key}`);
    await waitFor(() => tab(label));
    expect(tab(label).getAttribute('aria-selected')).toBe('true');
  });

  it('숫자 칸을 누르면 그 탭으로: 학생 → 학생 포인트, 사용 대기 쿠폰 → 쿠폰 사용 처리, 켜진 교환 상품 → 교환 상품', async () => {
    await points();
    await waitFor(() => document.querySelectorAll('[data-testid="stat"]').length === 3);
    const stat = (label: string) => [...document.querySelectorAll<HTMLButtonElement>('button[data-testid="stat"]')]
      .find((b) => textOf(b).startsWith(label))!;
    expect(stat('학생').getAttribute('aria-label')).toBe('학생 2명, 학생 포인트 탭 열기');

    await click(stat('학생'));
    expect(search()).toBe('?tab=students');
    await click(await waitFor(() => stat('켜진 교환 상품')));
    expect(search()).toBe('?tab=items');
    await click(await waitFor(() => stat('사용 대기 쿠폰')));
    expect(search()).toBe('');
    expect(tab('쿠폰 사용 처리').getAttribute('aria-selected')).toBe('true');
  });

  it('흐름 안내: 규칙이 없으면 크게 펼치고 빈 단계에 만들기 버튼 → 그 탭으로', async () => {
    await points();
    const flow = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="points-flow"]'));
    expect(flow.dataset.open).toBe('true');
    expect([...flow.querySelectorAll('[data-testid="flow-step"]')].map(textOf)).toEqual([
      '11단계: 출석하면 포인트포인트 규칙을 먼저 만들어요포인트 규칙 만들기',
      '22단계: 포인트로 상품 교환',
      '33단계: 학원에서 쿠폰 사용',
    ]);
    await click(button('포인트 규칙 만들기', flow)!);
    expect(search()).toBe('?tab=rules');
  });

  it('흐름 안내: 상품이 없으면 "교환 상품을 만들어요" + 버튼 (실장도)', async () => {
    api.getMyStores.mockResolvedValue([academy('MANAGER')]);
    api.getRewardRules.mockResolvedValue([{ ruleId: 1, name: '출석 3번마다 +10점', iconKey: null, metric: 'ATTENDANCE_DAYS', threshold: 3, period: 'MONTH', points: 10, active: true }]);
    api.getExchangeItems.mockResolvedValue([]);
    await points();
    const flow = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="points-flow"]'));
    expect(flow.dataset.open).toBe('true');
    expect(textOf(flow)).toContain('교환 상품을 만들어요');
    expect(textOf(flow)).not.toContain('포인트 규칙을 먼저 만들어요');
    await click(button('교환 상품 만들기', flow)!);
    expect(search()).toBe('?tab=items');
  });

  it('흐름 안내: 규칙·상품을 다 만들었으면 한 줄로 접힌다', async () => {
    api.getRewardRules.mockResolvedValue([{ ruleId: 1, name: '출석 3번마다 +10점', iconKey: null, metric: 'ATTENDANCE_DAYS', threshold: 3, period: 'MONTH', points: 10, active: true }]);
    await points();
    const flow = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="points-flow"]'));
    expect(flow.tagName).toBe('DETAILS');
    expect(flow.dataset.open).toBe('false');
    expect(textOf(flow.querySelector('summary')!)).toBe('포인트 흐름: ① 출석하면 포인트 → ② 포인트로 상품 교환 → ③ 학원에서 쿠폰 사용');
    expect(flow.querySelector('button')).toBeNull();
  });

  it('쿠폰 사용 처리 탭: 학생 교환 쿠폰만(recipient=STUDENT), 받은 사람 필터는 학생만, 코드로 사용 처리', async () => {
    api.redeemCoupon.mockResolvedValue({ ...studentCoupon, status: 'USED' });
    await points('/stores/1/points?tab=coupons');
    await waitFor(() => document.querySelector('[data-testid="issued-coupon"]'));

    expect(tab('쿠폰 사용 처리').getAttribute('aria-selected')).toBe('true');
    expect(api.searchCoupons).toHaveBeenCalledWith(1, expect.objectContaining({ recipient: 'STUDENT', page: 0 }));
    const filter = document.querySelector<HTMLSelectElement>('select[aria-label="학생"]')!;
    expect([...filter.options].map((o) => o.textContent)).toEqual(['모든 학생']);
    expect(document.querySelector('optgroup')).toBeNull();

    await type(document.querySelector<HTMLInputElement>('input[placeholder="ABCDE-23456"]')!, 'ABCDE-23456');
    await click(button('사용 처리')!);
    await waitFor(() => document.querySelector('[data-testid="used-notice"]'));
    expect(api.redeemCoupon).toHaveBeenCalledWith(1, 'ABCDE-23456');
    expect(textOf(document.querySelector('[data-testid="used-notice"]')!)).toContain('김민준 님의 과자 1봉, 사용 처리했어요');
  });

  it('쿠폰 사용 처리 탭의 교환 취소 안내는 같은 화면의 학생 포인트 탭(?tab=students)으로', async () => {
    await points('/stores/1/points?tab=coupons');
    const row = await waitFor(() => document.querySelector('[data-testid="issued-coupon"]'));
    const link = [...row.querySelectorAll('a')].find((a) => textOf(a) === '교환 취소는 학생 포인트 탭에서')!;
    expect(link.getAttribute('href')).toBe('/stores/1/points?tab=students');

    await click(link);
    expect(search()).toBe('?tab=students');
    await waitFor(() => tab('학생 포인트').getAttribute('aria-selected') === 'true');
  });
});

describe('빈 화면: 일러스트 + 안내 + 다음 행동 (권한 없으면 안내만)', () => {
  it('수업·시간표 (원장·실장): 헤더와 빈 화면(기본 시간표 보기)에 "수업 만들기"', async () => {
    api.getMyStores.mockResolvedValue([academy('MANAGER')]);
    await page('/stores/1/classes', <ClassesPage />, '/stores/:storeId/classes');
    const empty = await waitFor(() => document.querySelector('[data-testid="empty-state"]'));

    expect(h1()).toBe('수업·시간표');
    expect(textOf(empty)).toContain('아직 수업이 없어요');
    expect(empty.querySelector('svg[aria-hidden="true"]')).not.toBeNull();
    expect(button('수업 만들기', empty)).not.toBeNull();
    expect(button('수업 만들기', document.querySelector('h1')!.closest('div')!.parentElement!)).not.toBeNull();
  });

  it('학생 (원장·실장): 빈 화면의 "학생 등록"을 누르면 등록 폼이 열리고 헤더 버튼은 숨는다', async () => {
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    const empty = await waitFor(() => document.querySelector('[data-testid="empty-state"]'));
    expect(textOf(empty)).toContain('아직 학생이 없어요');
    expect(document.querySelector('[data-testid="student-register-form"]')).toBeNull();

    await click(button('학생 등록', empty)!);
    expect(document.querySelector('[data-testid="student-register-form"]')).not.toBeNull();
    expect(button('학생 등록')).toBeNull();
    await click(button('취소')!);
    expect(document.querySelector('[data-testid="student-register-form"]')).toBeNull();
  });

  it('담당 수업 (강사): 버튼 없이 누구에게 요청할지 안내', async () => {
    api.getMyStores.mockResolvedValue([academy('EMPLOYEE')]);
    await page('/stores/1/my-classes', <MyClassesPage />, '/stores/:storeId/my-classes');
    await waitFor(() => document.body.textContent?.includes('맡은 수업이 없어요'));
    const empty = [...document.querySelectorAll('[data-testid="empty-state"]')].find((e) => textOf(e).includes('맡은 수업이 없어요'))!;

    expect(h1()).toBe('담당 수업');
    expect(textOf(empty)).toContain('원장님이 수업에 담당 강사로 지정하면 여기에 보여요');
    expect(empty.querySelector('button, a')).toBeNull();
  });
});

describe('학생 화면 배치', () => {
  beforeEach(() => {
    api.getStudents.mockImplementation((_: number, filter: { status: string }) =>
      Promise.resolve(filter.status === 'ACTIVE' ? [student(31, '김민준'), student(32, '박서연')] : []));
    api.getStudent.mockResolvedValue({
      student: { ...student(31, '김민준'), status: 'ACTIVE' }, consents: [], birthDateConsented: true,
    });
  });

  it('데스크톱(lg 이상): 왼쪽 목록 | 오른쪽 상세·출석 달력, 숫자 요약은 수강 중 / 동의 대기', async () => {
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    await waitFor(() => document.querySelectorAll('[data-testid="student-row"]').length === 2);
    expect([...document.querySelectorAll('[data-testid="stat"]')].map(textOf)).toEqual(['수강 중2명', '동의 대기0명']);
    const column = document.querySelector('[data-testid="student-detail-column"]')!;
    expect(textOf(column)).toContain('왼쪽 목록에서 학생을 고르면');

    await click(document.querySelectorAll('[data-testid="student-row"]')[0]);
    await waitFor(() => textOf(column).includes('김민준 · 수강 중'));
    expect(textOf(column)).toContain('출석 달력');
    expect(document.querySelector('[data-testid="student-sheet"]')).toBeNull();
  });

  it('좁은 화면: 학생을 누르면 오른쪽 시트에 상세가 열리고, 닫으면 목록 그대로', async () => {
    media.desktop = false;
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    await waitFor(() => document.querySelectorAll('[data-testid="student-row"]').length === 2);
    expect(document.querySelector('[data-testid="student-detail-column"]')).toBeNull();

    await click(document.querySelectorAll('[data-testid="student-row"]')[0]);
    const sheet = await waitFor(() => document.querySelector('[data-testid="student-sheet"]'));
    await waitFor(() => textOf(sheet).includes('김민준 · 수강 중'));
    expect(sheet.getAttribute('role')).toBe('dialog');

    await click(button('닫기', sheet)!);
    await waitFor(() => !document.querySelector('[data-testid="student-sheet"]'));
    expect(document.querySelectorAll('[data-testid="student-row"]')).toHaveLength(2);
  });
  it('보관 기간이 끝나 파기를 기다리는 학생이 있으면 수만 안내하고(이름 없음), 없으면 안내도 없다', async () => {
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    await waitFor(() => document.querySelectorAll('[data-testid="student-row"]').length === 2);
    expect(document.querySelector('[data-testid="purge-pending-notice"]')).toBeNull();
    cleanup();

    api.getPurgePending.mockResolvedValue({ count: 2 });
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    const notice = await waitFor(() => document.querySelector('[data-testid="purge-pending-notice"]'));
    expect(textOf(notice)).toBe('보관 기간이 끝난 학생 2명 · 파기 대기. 목록에서는 빠졌고, 기록은 곧 지워져요.');
    expect(notice.getAttribute('role')).toBe('status');
    expect(api.getPurgePending).toHaveBeenCalledWith(1);
  });
});

describe('설정 섹션 순서', () => {
  const ids = (store: MyStore) => settingsSections(store).map((s) => s.id);

  it('학원 원장: 초대 → 구성원 → 출석 태블릿 → 학원 설정 → 근태 → 급여, 실장은 앞 셋만', () => {
    expect(ids(academy('OWNER'))).toEqual(['invitation', 'members', 'kiosk-devices', 'academy-settings', 'attendance-settings', 'pay-settings']);
    expect(ids(academy('MANAGER'))).toEqual(['invitation', 'members', 'kiosk-devices']);
    expect(settingsSections(academy('OWNER')).map((s) => s.label)).toEqual(['초대 코드', '강사', '출석 태블릿', '학원 설정', '근태 설정', '급여 설정']);
  });

  it('매장은 지금 순서 그대로 (PR 3d에서 정리)', () => {
    expect(ids({ ...academy('OWNER'), type: 'STORE' })).toEqual(['invitation', 'members', 'attendance-settings', 'pay-settings']);
  });
});

describe('표 → 모바일 카드 (md 미만)', () => {
  it('학생 월 마감 요약: md 미만은 학생마다 카드(이름·출석 숫자·나머지), md 이상은 표', () => {
    const html = markup(<ClosingSummaryTable closing={{
      closingId: 1, month: '2027-03', closedAt: '2027-04-01T09:00:00', closedByName: '원장', cancelledAt: null, cancelledByName: null,
      summaries: [{ studentId: 1, name: '김민준', sessionCount: 8, attendedCount: 7, lateCount: 1, earlyLeaveCount: 0,
        absentCount: 1, excusedCount: 0, missingCheckOutCount: 0, attendanceDays: 7, perfect: false }],
    }} />);
    expect(html).toMatch(/<ul class="[^"]*md:hidden" data-testid="closing-summary-cards">/);
    expect(html).toMatch(/<div class="hidden overflow-x-auto md:block"><table/);
    const card = /data-testid="closing-summary-cards">(.*?)<\/ul>/s.exec(html)![1];
    expect(card).toContain('김민준');
    expect(card.replace(/<[^>]+>/g, '')).toContain('출석 7/8');
    expect(card.replace(/<[^>]+>/g, '')).toContain('지각 1 · 조퇴 0 · 결석 1 · 사유 결석 0');
  });

  it('학생 목록 필터: 검색 한 줄, 그 아래 반·소속 반을 나란히 (라벨은 각 필터 바로 위)', async () => {
    api.getStudentGroups.mockResolvedValue([{ groupId: 1, name: '초등부', sortOrder: 1, studentCount: 0 }]);
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    const filters = await waitFor(() => document.getElementById('student-group-filter') && document.querySelector('[data-testid="student-filters"]'));
    const [searchRow, selectRow] = [...filters.children];
    expect(searchRow.querySelector('#student-search')).not.toBeNull();
    expect(selectRow.className).toContain('grid-cols-2');
    for (const id of ['student-class-filter', 'student-group-filter']) {
      const cell = document.getElementById(id)!.parentElement!;
      expect(cell.parentElement).toBe(selectRow);
      expect(cell.firstElementChild!.tagName).toBe('LABEL');
      expect(cell.firstElementChild!.className).toContain('whitespace-nowrap');
    }
  });

  it('학생 목록: 좁은 화면은 테두리 카드(이름 줄 + 반 줄), md 이상은 한 줄', async () => {
    api.getStudents.mockResolvedValue([student(31, '김민준')]);
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    const row = await waitFor(() => document.querySelector('[data-testid="student-row"]'));
    expect(row.className).toMatch(/\bflex-col\b.*\brounded-2xl border\b.*md:flex-row.*md:border-0/);
  });
});

describe('용어: 수업(시간표·출석 단위) / 소속 반(분류용 묶음)', () => {
  const everyDay = (classId: number, name: string): AcademyClass => ({
    classId, name, active: true, teacherMemberId: 7, teacherName: '김강사', students: [],
    schedules: [1, 2, 3, 4, 5, 6, 7].map((d) => ({
      scheduleId: classId * 10 + d, dayOfWeek: d, startTime: '15:00:00', endTime: '16:30:00', validFrom: '2020-01-01', validTo: null,
    })),
  });

  it('학생 목록: 필터 "수업 / 모든 수업", 수강 수업이 없으면 "수업 없음", 소속 반은 그대로', async () => {
    api.getStudents.mockResolvedValue([student(31, '김민준')]);
    api.getStudentGroups.mockResolvedValue([{ groupId: 1, name: '초등부', sortOrder: 1, studentCount: 0 }]);
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    const row = await waitFor(() => document.querySelector('[data-testid="student-row"]'));
    const classFilter = document.getElementById('student-class-filter') as HTMLSelectElement;
    expect(textOf(classFilter.parentElement!.querySelector('label')!)).toBe('수업');
    expect(classFilter.options[0].textContent).toBe('모든 수업');
    expect(textOf(document.getElementById('student-group-filter')!.parentElement!.querySelector('label')!)).toBe('소속 반');
    expect(textOf(row)).toContain('수업 없음');
  });

  it('학생 등록: "수강 수업 (선택)" + 출석 기준 도움말, 소속 반 도움말', async () => {
    api.getClasses.mockResolvedValue([everyDay(1, '초등 수학')]);
    await page('/stores/1/students', <StudentsPage />, '/stores/:storeId/students');
    await click(await waitFor(() => button('학생 등록')));
    const form = await waitFor(() => document.querySelector('[data-testid="student-register-form"]'));
    await waitFor(() => form.querySelector('legend'));
    expect(textOf(form.querySelector('legend')!)).toBe('수강 수업 (선택)');
    expect(textOf(form.querySelector('[data-testid="lesson-help"]')!)).toBe('출석과 시간표는 이 수업 기준이에요');
    expect(textOf(form.querySelector('[data-testid="group-help"]')!)).toBe('출석과는 상관없는 묶음이에요 (예: 초등부, 7세 해님반)');
  });

  it('수업·시간표: 기본은 시간표, 블록을 누르면 목록으로 바꿔 그 수업 관리를 펼친다 (?view=list)', async () => {
    api.getClasses.mockResolvedValue([everyDay(1, '초등 수학'), everyDay(2, '영어 A')]);
    await page('/stores/1/classes', <ClassesPage />, '/stores/:storeId/classes');
    await waitFor(() => document.querySelector('[data-testid="lesson-block"]'));
    expect(document.querySelector('[data-view="timetable"]')!.getAttribute('aria-pressed')).toBe('true');
    expect(document.querySelector('[data-testid="class-editor"]')).toBeNull();

    const english = [...document.querySelectorAll<HTMLButtonElement>('[data-testid="lesson-block"]')].find((b) => textOf(b).includes('영어 A'))!;
    await click(english);
    expect(search()).toBe('?view=list');
    const editor = await waitFor(() => document.getElementById('class-2'));
    expect(editor.querySelector('[aria-expanded="true"]')).not.toBeNull();
    expect(document.getElementById('class-1')!.querySelector('[aria-expanded="false"]')).not.toBeNull();
    expect(document.querySelector('[data-view="list"]')!.getAttribute('aria-pressed')).toBe('true');
  });

  it('헤더 "수업 만들기": 목록으로 바꾸고 새 수업 이름 칸에 포커스 (한 번 쓴 new=1은 지운다)', async () => {
    api.getClasses.mockResolvedValue([everyDay(1, '초등 수학')]);
    await page('/stores/1/classes', <ClassesPage />, '/stores/:storeId/classes');
    await waitFor(() => document.querySelector('[data-testid="lesson-block"]'));
    await click(button('수업 만들기', document.querySelector('h1')!.closest('div')!.parentElement!)!);
    await waitFor(() => document.activeElement?.id === 'new-class-name');
    expect(search()).toBe('?view=list');
  });
});
