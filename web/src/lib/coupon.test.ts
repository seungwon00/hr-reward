import { describe, expect, it } from 'vitest';
import type { Coupon } from '@/api/coupon';
import { endedLabel, formatCouponCode, isExpiringSoon, remainingLabel } from '@/lib/coupon';

const coupon = (overrides: Partial<Coupon>): Coupon => ({
  couponId: 1, memberId: 1, memberName: '직원', code: 'ABCDE23456', name: '음료 1잔 무료', description: null,
  source: 'MANUAL', reason: '대타 고마워요', status: 'AVAILABLE', issuedAt: '2030-12-03T15:00:00',
  expiresAt: '2030-12-10T00:00:00', lastValidDate: '2030-12-09', daysLeft: 6, issuedByName: '사장',
  usedAt: null, usedByName: null, cancelledAt: null, cancelledByName: null, cancelReason: null,
  ...overrides,
});

describe('formatCouponCode', () => {
  it('5자씩 끊는다', () => {
    expect(formatCouponCode('ABCDE23456')).toBe('ABCDE-23456');
  });
});

describe('remainingLabel', () => {
  it.each([
    [0, '오늘까지'],
    [1, '내일까지'],
    [2, '3일 남음'], // 오늘 포함
    [6, '7일 남음'],
  ])('%i → %s', (daysLeft, label) => {
    expect(remainingLabel(daysLeft)).toBe(label);
  });
});

describe('isExpiringSoon', () => {
  it('오늘 포함 3일 이하로 남은 사용 가능 쿠폰', () => {
    expect(isExpiringSoon(coupon({ daysLeft: 2 }))).toBe(true);
    expect(isExpiringSoon(coupon({ daysLeft: 3 }))).toBe(false);
    expect(isExpiringSoon(coupon({ status: 'EXPIRED', daysLeft: null }))).toBe(false);
  });
});

describe('endedLabel', () => {
  it('상태별 한 줄 설명', () => {
    expect(endedLabel(coupon({ status: 'USED', usedAt: '2030-12-05T12:00:00' }))).toBe('12/5 (목) 사용');
    expect(endedLabel(coupon({ status: 'EXPIRED' }))).toBe('12/9 (월)까지였어요');
    expect(endedLabel(coupon({ status: 'CANCELLED', cancelReason: '퇴사' }))).toBe('지급 취소 · 퇴사');
  });
});
