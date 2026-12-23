// @vitest-environment jsdom
import { Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Coupon } from '@/api/coupon';
import type { MyStore, StoreRole } from '@/api/store';
import CouponPage from '@/pages/CouponPage';
import { cleanup, click, render, textOf, waitFor } from '@/test/dom';

// 직원 쿠폰함 (설계 ui-refresh 12장 PR 3d): 상태 탭, 빈 화면(사용 가능이 비면 그림 + 안내, 거른 결과는 한 줄)

const api = vi.hoisted(() => ({ getMyStores: vi.fn(), getMyCoupons: vi.fn(), searchCoupons: vi.fn() }));
vi.mock('@/api/store', async (o) => ({ ...(await o<typeof import('@/api/store')>()), getMyStores: api.getMyStores }));
vi.mock('@/api/coupon', async (o) => ({
  ...(await o<typeof import('@/api/coupon')>()), getMyCoupons: api.getMyCoupons, searchCoupons: api.searchCoupons,
}));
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

const page = (path: string) => render(<Routes><Route path="/stores/:storeId/coupons" element={<CouponPage />} /></Routes>, { path });
const tab = (label: string) => [...document.querySelectorAll<HTMLButtonElement>('[role="tab"]')].find((t) => textOf(t) === label)!;

beforeEach(() => {
  api.getMyStores.mockResolvedValue([myStore('EMPLOYEE')]);
  api.getMyCoupons.mockResolvedValue([]);
  api.searchCoupons.mockResolvedValue({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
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

  it('주소에 ?tab=이 붙어 들어와도 쿠폰 화면이 열린다 (직원·매니저)', async () => {
    await page('/stores/3/coupons?tab=mine');
    await waitFor(() => document.querySelector('[data-testid="empty-state"]'));
    expect(textOf(document.querySelector('h1')!)).toBe('내 쿠폰');

    api.getMyStores.mockResolvedValue([myStore('MANAGER')]);
    await page('/stores/3/coupons?tab=issued');
    await waitFor(() => document.querySelector('h1'));
    expect(textOf(document.querySelector('h1')!)).toBe('쿠폰');
  });
});
