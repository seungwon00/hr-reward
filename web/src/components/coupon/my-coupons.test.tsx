// @vitest-environment jsdom
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Coupon } from '@/api/coupon';
import type { MyStore, StoreRole } from '@/api/store';
import CouponPage from '@/pages/CouponPage';
import { cleanup, click, render, textOf, waitFor } from '@/test/dom';

// 직원 쿠폰함 (설계 ui-refresh 12장 PR 3d): 상태 탭, 빈 화면(사용 가능이 비면 그림 + 안내, 거른 결과는 한 줄)

const api = vi.hoisted(() => ({
  getMyStores: vi.fn(), getMembers: vi.fn(), getMyCoupons: vi.fn(), searchCoupons: vi.fn(), getCouponTemplates: vi.fn(),
  getRewardRules: vi.fn(),
}));
vi.mock('@/api/store', async (o) => ({ ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores, getMembers: api.getMembers }));
vi.mock('@/api/coupon', async (o) => ({
  ...(await o<typeof import('@/api/coupon')>()), getMyCoupons: api.getMyCoupons, searchCoupons: api.searchCoupons,
  getCouponTemplates: api.getCouponTemplates,
}));
vi.mock('@/api/reward', async (o) => ({ ...(await o<typeof import('@/api/reward')>()), getRewardRules: api.getRewardRules }));
vi.mock('@/lib/currentUser', async (o) => ({
  ...(await o<typeof import('@/lib/currentUser')>()),
  useCurrentUser: () => ({ userId: 1, name: '직원', email: 'a@b.c', emailVerified: true }),
}));

const myStore = (role: StoreRole): MyStore => ({
  storeId: 3, name: '한빛', type: 'STORE', role, status: 'ACTIVE', pendingCount: null, memberCount: null, availableCouponCount: null,
});
const coupon: Coupon = {
  couponId: 7, memberId: 2, memberName: '직원', studentId: null, studentName: null, templateId: 1, code: 'ABCDE23456',
  name: '음료 1잔', description: null, iconKey: null, source: 'MANUAL', reason: null, status: 'AVAILABLE',
  issuedAt: '2030-01-05T10:00:00', expiresAt: '2030-02-05T00:00:00', lastValidDate: '2030-02-04', daysLeft: 20,
  issuedByName: '사장', usedAt: null, usedByName: null, cancelledAt: null, cancelledByName: null, cancelReason: null,
};

/** 지금 주소의 ?tab= (탭 전환이 URL에 남는지) */
function Search() {
  return <output data-testid="search">{useLocation().search}</output>;
}
const page = (path: string) => render(
  <><Routes><Route path="/stores/:storeId/coupons" element={<CouponPage />} /></Routes><Search /></>, { path },
);
const search = () => document.querySelector('[data-testid="search"]')!.textContent;
const tabLabels = () => [...document.querySelectorAll('[role="tablist"][aria-label="쿠폰 화면"] [role="tab"]')].map((t) => textOf(t));
const selected = () => textOf(document.querySelector('[role="tablist"][aria-label="쿠폰 화면"] [aria-selected="true"]')!);
const tab = (label: string) => [...document.querySelectorAll<HTMLButtonElement>('[role="tab"]')].find((t) => textOf(t) === label)!;

beforeEach(() => {
  api.getMyStores.mockResolvedValue([myStore('EMPLOYEE')]);
  api.getMyCoupons.mockResolvedValue([]);
  api.searchCoupons.mockResolvedValue({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
  api.getMembers.mockResolvedValue([]);
  api.getCouponTemplates.mockResolvedValue([]);
  api.getRewardRules.mockResolvedValue([]);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe('직원 쿠폰함', () => {
  it('사용 가능한 쿠폰이 없으면 그림 + 안내, 직원에게는 버튼이 없다', async () => {
    await page('/stores/3/coupons');
    const empty = await waitFor(() => document.querySelector('[data-testid="empty-state"]'));

    expect(textOf(document.querySelector('h1')!)).toBe('내 쿠폰');
    expect(textOf(empty)).toContain('사용할 수 있는 쿠폰이 없어요');
    expect(empty.querySelector('svg[aria-hidden="true"]')).not.toBeNull();
    expect(empty.querySelector('a, button')).toBeNull();
  });

  it('사용 완료·만료 탭에서 없으면 그림 없이 한 줄', async () => {
    await page('/stores/3/coupons');
    await waitFor(() => document.querySelector('[data-testid="empty-state"]'));

    await click(tab('사용 완료'));
    await waitFor(() => textOf(document.body).includes('사용한 쿠폰이 없어요.'));
    expect(api.getMyCoupons).toHaveBeenLastCalledWith(3, 'USED');
    expect(document.querySelector('[data-testid="empty-state"]')).toBeNull();

    await click(tab('만료'));
    await waitFor(() => textOf(document.body).includes('만료된 쿠폰이 없어요.'));
  });

  it('쿠폰이 있으면 카드 목록 (아이콘 + 이름 + 남은 기간)', async () => {
    api.getMyCoupons.mockResolvedValue([coupon]);
    await page('/stores/3/coupons');
    const card = await waitFor(() => document.querySelector('[data-testid="my-coupon"]'));
    expect(textOf(card)).toContain('음료 1잔');
    expect(tab('사용 가능').getAttribute('aria-selected')).toBe('true');
  });

  it('직원은 쿠폰함만: ?tab=이 붙어 와도 내 쿠폰이 열리고, 상태 탭은 주소에 남기지 않는다', async () => {
    await page('/stores/3/coupons?tab=mine');
    await waitFor(() => document.querySelector('[data-testid="empty-state"]'));
    expect(textOf(document.querySelector('h1')!)).toBe('내 쿠폰');
    expect(document.querySelector('[aria-label="쿠폰 화면"]')).toBeNull();

    await click(tab('만료'));
    await waitFor(() => textOf(document.body).includes('만료된 쿠폰이 없어요.'));
    expect(search()).toBe('?tab=mine');
  });
});

describe('관리자 쿠폰 탭 (?tab=, 설계 2.2)', () => {
  it('탭 순서: 사용 처리 / 지급 / 쿠폰 종류 / 보상 규칙 (+ 매니저 내 쿠폰)', async () => {
    api.getMyStores.mockResolvedValue([myStore('OWNER')]);
    await page('/stores/3/coupons');
    await waitFor(() => tabLabels().length > 0);
    expect(tabLabels()).toEqual(['사용 처리', '지급', '쿠폰 종류', '보상 규칙']);
    expect(selected()).toBe('사용 처리');

    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await page('/stores/3/coupons');
    await waitFor(() => tabLabels().length > 0);
    expect(tabLabels()).toEqual(['사용 처리', '지급', '쿠폰 종류', '보상 규칙', '내 쿠폰']);
  });

  it.each([
    ['issued', '사용 처리'], ['issue', '지급'], ['templates', '쿠폰 종류'], ['rules', '보상 규칙'], ['mine', '내 쿠폰'],
  ])('매니저: ?tab=%s가 그대로 열린다', async (value, label) => {
    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await page(`/stores/3/coupons?tab=${value}`);
    await waitFor(() => tabLabels().length > 0);
    expect(selected()).toBe(label);
  });

  it('모르는 ?tab= 값이면 첫 탭(사용 처리)', async () => {
    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await page('/stores/3/coupons?tab=nope');
    await waitFor(() => tabLabels().length > 0);
    expect(selected()).toBe('사용 처리');
  });

  it('역할 때문에 없는 탭: 사장님의 ?tab=mine은 첫 탭', async () => {
    api.getMyStores.mockResolvedValue([myStore('OWNER')]);
    await page('/stores/3/coupons?tab=mine');
    await waitFor(() => tabLabels().length > 0);
    expect(selected()).toBe('사용 처리');
    expect(api.getMyCoupons).not.toHaveBeenCalled();
  });

  it('탭을 고르면 ?tab=에 남고, 첫 탭은 주소에서 지운다', async () => {
    api.getMyStores.mockResolvedValue([myStore('OWNER')]);
    await page('/stores/3/coupons');
    await waitFor(() => tabLabels().length > 0);
    await click(document.querySelector('[role="tablist"][aria-label="쿠폰 화면"] [data-tab="templates"]')!);
    expect(search()).toBe('?tab=templates');
    await click(document.querySelector('[role="tablist"][aria-label="쿠폰 화면"] [data-tab="issued"]')!);
    expect(search()).toBe('');
  });
});

describe('쿠폰 빈 화면 (역할별)', () => {
  it('쿠폰 종류가 없으면 빈 화면 + 쿠폰 종류 만들기 (관리자)', async () => {
    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await page('/stores/3/coupons?tab=templates');
    const empty = await waitFor(() => document.querySelector('[data-testid="empty-state"]'));
    expect(textOf(empty)).toContain('아직 쿠폰 종류가 없어요');
    expect(textOf(empty.querySelector('button')!)).toBe('쿠폰 종류 만들기');
  });

  it('보상 규칙: 사장님은 만들기 버튼, 매니저는 버튼 대신 "사장님께 요청하세요"', async () => {
    api.getCouponTemplates.mockResolvedValue([{ templateId: 1, name: '음료', description: null, iconKey: null, validDays: 30, active: true }]);
    api.getMyStores.mockResolvedValue([myStore('OWNER')]);
    await page('/stores/3/coupons?tab=rules');
    let empty = await waitFor(() => document.querySelector('[data-testid="empty-state"]'));
    expect(textOf(empty.querySelector('button')!)).toBe('규칙 만들기');

    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await page('/stores/3/coupons?tab=rules');
    empty = await waitFor(() => document.querySelector('[data-testid="empty-state"]'));
    expect(textOf(empty)).toContain('사장님께 요청하세요');
    expect(empty.querySelector('button')).toBeNull();
  });
});
