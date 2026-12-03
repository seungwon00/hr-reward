import type { Coupon, CouponStatus } from '@/api/coupon';
import { dayLabel } from '@/lib/schedule';

// 쿠폰 화면 표시 규칙

/** "ABCDE23456" → "ABCDE-23456" (읽기 쉽게 5자씩) */
export const formatCouponCode = (code: string) => (code.length === 10 ? `${code.slice(0, 5)}-${code.slice(5)}` : code);

export const COUPON_STATUS_LABEL: Record<CouponStatus, string> = {
  AVAILABLE: '사용 가능',
  USED: '사용 완료',
  EXPIRED: '만료',
  CANCELLED: '지급 취소',
};

/** 만료가 가까운 쿠폰 강조 기준: 남은 날이 이 값 이하 (오늘 포함 3일) */
export const EXPIRING_SOON_DAYS = 2;

/** 사용 가능 쿠폰의 남은 기간. "오늘까지", "내일까지", "3일 남음" */
export function remainingLabel(daysLeft: number): string {
  if (daysLeft <= 0) return '오늘까지';
  if (daysLeft === 1) return '내일까지';
  return `${daysLeft + 1}일 남음`;
}

export const isExpiringSoon = (coupon: Coupon) =>
  coupon.status === 'AVAILABLE' && coupon.daysLeft !== null && coupon.daysLeft <= EXPIRING_SOON_DAYS;

/** 사용 완료·만료·취소 쿠폰 한 줄 설명 */
export function endedLabel(coupon: Coupon): string {
  switch (coupon.status) {
    case 'USED':
      return `${dayLabel((coupon.usedAt ?? '').slice(0, 10))} 사용`;
    case 'EXPIRED':
      return `${dayLabel(coupon.lastValidDate)}까지였어요`;
    case 'CANCELLED':
      return `지급 취소${coupon.cancelReason ? ` · ${coupon.cancelReason}` : ''}`;
    default:
      return `${dayLabel(coupon.lastValidDate)}까지`;
  }
}

/** 취소자 표시: 시스템 취소(퇴사)면 "자동 취소" */
export const cancelledByLabel = (coupon: Coupon) => coupon.cancelledByName ?? '자동 취소';
