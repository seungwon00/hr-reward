// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Coupon } from '@/api/coupon';
import { IssuedPanel } from '@/components/coupon/issued-panel';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

const api = vi.hoisted(() => ({ searchCoupons: vi.fn(), cancelCoupon: vi.fn(), getMembers: vi.fn() }));
vi.mock('@/api/coupon', async (original) => ({ ...(await original<typeof import('@/api/coupon')>()), ...api }));
vi.mock('@/api/store', async (original) => ({ ...(await original<typeof import('@/api/store')>()), getMembers: api.getMembers }));

const COUPON: Coupon = {
  couponId: 42, memberId: 2, memberName: '박직원', studentId: null, studentName: null, templateId: 1, code: 'ABCDE12345', name: '음료 1잔 무료', description: null, iconKey: null,
  source: 'MANUAL', reason: '수고했어요', status: 'AVAILABLE', issuedAt: '2030-01-05T10:00:00', expiresAt: '2030-02-05T00:00:00',
  lastValidDate: '2030-02-04', daysLeft: 20, issuedByName: '김사장', usedAt: null, usedByName: null, cancelledAt: null,
  cancelledByName: null, cancelReason: null,
};

beforeEach(() => {
  api.searchCoupons.mockResolvedValue({ items: [COUPON], page: 0, size: 20, totalElements: 1, totalPages: 1 });
  api.getMembers.mockResolvedValue([]);
  api.cancelCoupon.mockResolvedValue({ ...COUPON, status: 'CANCELLED' });
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

async function openCancelDialog() {
  await render(<IssuedPanel storeId={1} myUserId={1} tabs={null} refreshKey={0} />);
  // 위쪽 상태 필터에도 "지급 취소"가 있어서 쿠폰 줄 안의 버튼을 누른다
  const row = await waitFor(() => document.querySelector('li'));
  await click(button('지급 취소', row)!);
  return waitFor(dialog);
}

describe('쿠폰 지급 취소 다이얼로그 (jsdom)', () => {
  it('취소 사유(선택, 100자)를 입력해 빨간 버튼으로 확인하면 사유가 요청에 들어간다', async () => {
    const d = await openCancelDialog();
    const confirmButton = button('지급 취소', d)!;

    expect(textOf(d)).toContain('박직원님의 "음료 1잔 무료" 쿠폰 지급을 취소할까요?');
    expect(d.querySelector('[data-testid="prompt-count"]')!.textContent).toBe('0/100');
    expect(confirmButton.className).toContain('text-destructive');
    await type(d.querySelector('textarea')!, '잘못 지급했어요');
    await click(confirmButton);

    await waitFor(() => api.cancelCoupon.mock.calls.length > 0);
    expect(api.cancelCoupon).toHaveBeenCalledWith(1, 42, '잘못 지급했어요');
  });

  it('닫기면 요청이 나가지 않는다', async () => {
    const d = await openCancelDialog();
    await click(button('닫기', d)!);
    await waitFor(() => !dialog());

    expect(api.cancelCoupon).not.toHaveBeenCalled();
  });
});
