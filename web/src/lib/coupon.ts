import type { Coupon, CouponStatus } from '@/api/coupon';
import { josa, type OrgTerms } from '@/lib/orgTerms';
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
      // 사유가 없으면 누가 취소했는지 알려 준다 (퇴사 자동 취소는 사유 "퇴사"가 있다)
      return coupon.cancelReason
        ? `지급 취소 · ${coupon.cancelReason}`
        : `${coupon.cancelledByName ?? '관리자'}님이 지급을 취소했어요`;
    default:
      return `${dayLabel(coupon.lastValidDate)}까지`;
  }
}

/** 취소자 표시: 시스템 취소(퇴사)면 "자동 취소" */
export const cancelledByLabel = (coupon: Coupon) => coupon.cancelledByName ?? '자동 취소';

/** 1인당 최대 장수, 한 번에 지급하는 총 장수(인원 × 1인당 장수) 상한. 서버와 같은 값 */
export const MAX_QUANTITY = 10;
export const MAX_TOTAL_PER_ISSUE = 100;

/** "2명에게 3장씩 지급 (총 6장)" */
export const issueButtonLabel = (people: number, quantity: number) =>
  `${people}명에게 ${quantity}장씩 지급 (총 ${people * quantity}장)`;

/** 지급 버튼을 누를 수 없는 이유 (없으면 빈 배열). 버튼 옆에 안내한다. 지급 사유는 선택이라 조건이 아니다 */
export function issueBlockers({ people, quantity }: { people: number; quantity: number }): string[] {
  const blockers: string[] = [];
  if (people === 0) blockers.push('받을 사람을 한 명 이상 골라 주세요.');
  if (people * quantity > MAX_TOTAL_PER_ISSUE) {
    blockers.push(`한 번에 최대 ${MAX_TOTAL_PER_ISSUE}장까지 지급할 수 있어요. 인원이나 1인당 장수를 줄여 주세요.`);
  }
  return blockers;
}

export interface CouponGroup {
  key: string;
  coupons: Coupon[];
}

/**
 * 쿠폰함 묶음: 같은 쿠폰 종류 + 같은 마지막 사용일 + 같은 사유 + 같은 상태면 "음료 1잔 무료 × 3"으로 묶는다.
 * 1장 = 1회 사용이라 사용하면 사용 가능 탭의 묶음 장수가 줄어든다. 순서는 각 묶음의 첫 쿠폰 위치를 따른다
 */
export function groupCoupons(coupons: Coupon[]): CouponGroup[] {
  const groups = new Map<string, Coupon[]>();
  for (const c of coupons) {
    const key = [c.templateId, c.lastValidDate, c.reason ?? '', c.status].join('|');
    groups.set(key, [...(groups.get(key) ?? []), c]);
  }
  return [...groups].map(([key, list]) => ({ key, coupons: list }));
}

/** 받은 사람 이름: 직원 쿠폰이면 직원, 학원 학생의 포인트 교환 쿠폰이면 학생 */
export const recipientName = (coupon: Pick<Coupon, 'memberName' | 'studentName'>) =>
  coupon.memberName ?? coupon.studentName ?? '';

/** 쿠폰 코드 입력 라벨: 학원은 학생이 포인트로 바꾼 쿠폰도 여기서 쓴다 */
export const redeemCodeLabel = (terms: OrgTerms) =>
  terms.type === 'ACADEMY' ? `${terms.member}·학생이 보여 준 쿠폰 코드` : `${josa(terms.member, '이')} 보여 준 쿠폰 코드`;
