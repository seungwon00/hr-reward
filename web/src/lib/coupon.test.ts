import { describe, expect, it } from 'vitest';
import type { Coupon } from '@/api/coupon';
import {
  endedLabel, formatCouponCode, groupCoupons, isExpiringSoon, issueBlockers, issueButtonLabel, remainingLabel,
} from '@/lib/coupon';

const coupon = (overrides: Partial<Coupon>): Coupon => ({
  couponId: 1, memberId: 1, memberName: '직원', studentId: null, studentName: null, templateId: 7, code: 'ABCDE23456', name: '음료 1잔 무료', description: null, iconKey: null,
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
    // 취소 사유가 없으면 누가 취소했는지
    expect(endedLabel(coupon({ status: 'CANCELLED', cancelReason: null, cancelledByName: '김사장' })))
      .toBe('김사장님이 지급을 취소했어요');
  });
});

describe('issueButtonLabel', () => {
  it('인원, 1인당 장수, 총 장수', () => {
    expect(issueButtonLabel(2, 3)).toBe('2명에게 3장씩 지급 (총 6장)');
    expect(issueButtonLabel(1, 1)).toBe('1명에게 1장씩 지급 (총 1장)');
  });
});

describe('issueBlockers', () => {
  it('누를 수 있으면 빈 배열', () => {
    expect(issueBlockers({ people: 2, quantity: 3 })).toEqual([]);
    expect(issueBlockers({ people: 10, quantity: 10 })).toEqual([]); // 정확히 100장
  });

  it('직원 미선택, 총 100장 초과를 알려 준다 (지급 사유는 선택이라 조건 아님)', () => {
    expect(issueBlockers({ people: 0, quantity: 1 })).toEqual(['받을 사람을 한 명 이상 골라 주세요.']);
    expect(issueBlockers({ people: 11, quantity: 10 })).toHaveLength(1);
  });
});

describe('groupCoupons', () => {
  it('같은 종류·마지막 사용일·사유·상태면 묶는다', () => {
    const groups = groupCoupons([
      coupon({ couponId: 1 }),
      coupon({ couponId: 2, reason: '오픈 준비' }),
      coupon({ couponId: 3 }),
      coupon({ couponId: 4, lastValidDate: '2030-12-31' }),
      coupon({ couponId: 5, templateId: 8 }),
      coupon({ couponId: 6, status: 'USED' }),
    ]);

    expect(groups.map((g) => g.coupons.map((c) => c.couponId))).toEqual([[1, 3], [2], [4], [5], [6]]);
  });

  it('사유가 없는 것끼리도 묶고, 사유가 있는 것과는 나눈다', () => {
    const groups = groupCoupons([
      coupon({ couponId: 1, reason: null }),
      coupon({ couponId: 2 }),
      coupon({ couponId: 3, reason: null }),
    ]);

    expect(groups.map((g) => g.coupons.map((c) => c.couponId))).toEqual([[1, 3], [2]]);
  });
});
