import { apiRequest } from '@/api/client';
import type { Grade } from '@/api/academy';
import type { Coupon } from '@/api/coupon';

// 학생 포인트 (원장·실장, 학원만): 포인트 규칙(API 이름은 reward-rules), 교환 상품, 학생별 포인트·수동 지급/차감·교환, 학생 월 마감

export type RewardMetric = 'ATTENDANCE_DAYS' | 'PERFECT_MONTH';
export type RulePeriod = 'MONTH' | 'ALL';

export interface RewardRule {
  ruleId: number;
  name: string;
  /** null·모르는 키면 기본 별 아이콘 */
  iconKey: string | null;
  metric: RewardMetric;
  threshold: number;
  period: RulePeriod;
  points: number;
  active: boolean;
}

export interface ExchangeItem {
  itemId: number;
  templateId: number;
  name: string;
  description: string | null;
  /** 쿠폰 종류의 아이콘 */
  iconKey: string | null;
  validDays: number;
  price: number;
  active: boolean;
  /** 상품과 쿠폰 종류가 모두 켜져 있어 지금 바꿀 수 있음 */
  available: boolean;
}

export type LedgerType = 'EARN_RULE' | 'EARN_MANUAL' | 'ADJUST' | 'SPEND_EXCHANGE' | 'REVERSAL';

export interface LedgerEntry {
  entryId: number;
  amount: number;
  type: LedgerType;
  memo: string | null;
  periodKey: string | null;
  refType: 'VISIT' | 'STUDENT_CLOSING' | 'EXCHANGE_ITEM' | 'LEDGER' | null;
  refId: number | null;
  /** 나중에 되돌려진 행 */
  reversed: boolean;
  /** 교환 취소(환불) 행: 쿠폰을 취소하며 남긴 사유 */
  cancelReason: string | null;
  createdAt: string;
}

export interface RuleProgress {
  ruleId: number;
  name: string;
  iconKey: string | null;
  threshold: number;
  period: RulePeriod;
  points: number;
  count: number;
  remaining: number;
}

/**
 * 다음 목표 교환 상품 (서버가 계산). 바꿀 수 있는 상품이 있으면 그중 가장 비싼 것(pointsLeft 0),
 * 없으면 아직 못 바꾸는 상품 중 가장 싼 것. 켜진 상품이 없으면 응답에서 null
 */
export interface NextItem {
  itemName: string;
  iconKey: string | null;
  price: number;
  /** 0이면 지금 바꿀 수 있음 */
  pointsLeft: number;
  /**
   * 출석을 1번씩 늘려 보며 켜진 출석 규칙이 주는 포인트를 더해, 남은 포인트에 닿는 출석 횟수 (서버 NextItem.pick).
   * 바꿀 수 있거나 환산 못 하면 null (규칙 없음, "달마다 새로"만 있고 이번 달 안에 못 닿음, 50번 넘게 걸림)
   */
  attendancesLeft: number | null;
}

export interface StudentPoints {
  studentId: number;
  name: string;
  /** 음수일 수 있다 (적립 취소). 음수면 교환만 막힌다 */
  balance: number;
  progress: RuleProgress[];
  nextItem: NextItem | null;
  ledger: LedgerEntry[];
  coupons: Coupon[];
}

export interface StudentBalance {
  studentId: number;
  name: string;
  grade: Grade;
  balance: number;
}

export interface ClosingSummary {
  studentId: number;
  name: string;
  sessionCount: number;
  attendedCount: number;
  lateCount: number;
  earlyLeaveCount: number;
  absentCount: number;
  excusedCount: number;
  missingCheckOutCount: number;
  attendanceDays: number;
  perfect: boolean;
}

export interface StudentClosing {
  closingId: number;
  month: string;
  closedAt: string;
  closedByName: string;
  cancelledAt: string | null;
  cancelledByName: string | null;
  summaries: ClosingSummary[];
}

const base = (storeId: number) => `/api/v1/stores/${storeId}`;

export const getRewardRules = (storeId: number) => apiRequest<RewardRule[]>(`${base(storeId)}/student-reward-rules`);

export const createRewardRule = (storeId: number, body: {
  name: string; metric: RewardMetric; threshold?: number; period?: RulePeriod; points: number; iconKey?: string;
}) => apiRequest<RewardRule>(`${base(storeId)}/student-reward-rules`, { method: 'POST', body });

/** iconKey: 생략이면 그대로, ""이면 지우기 */
export const updateRewardRule = (storeId: number, ruleId: number, body: { name: string; points: number; iconKey?: string }) =>
  apiRequest<RewardRule>(`${base(storeId)}/student-reward-rules/${ruleId}`, { method: 'PATCH', body });

export const setRewardRuleActive = (storeId: number, ruleId: number, active: boolean) =>
  apiRequest<RewardRule>(`${base(storeId)}/student-reward-rules/${ruleId}/${active ? 'activate' : 'deactivate'}`,
    { method: 'POST' });

export const getExchangeItems = (storeId: number) => apiRequest<ExchangeItem[]>(`${base(storeId)}/point-exchange-items`);

export const createExchangeItem = (storeId: number, body: { templateId: number; price: number }) =>
  apiRequest<ExchangeItem>(`${base(storeId)}/point-exchange-items`, { method: 'POST', body });

export const changeExchangePrice = (storeId: number, itemId: number, price: number) =>
  apiRequest<ExchangeItem>(`${base(storeId)}/point-exchange-items/${itemId}`, { method: 'PATCH', body: { price } });

export const setExchangeItemActive = (storeId: number, itemId: number, active: boolean) =>
  apiRequest<ExchangeItem>(`${base(storeId)}/point-exchange-items/${itemId}/${active ? 'activate' : 'deactivate'}`,
    { method: 'POST' });

export const getStudentBalances = (storeId: number) => apiRequest<StudentBalance[]>(`${base(storeId)}/student-points`);

export const getStudentPoints = (storeId: number, studentId: number) =>
  apiRequest<StudentPoints>(`${base(storeId)}/students/${studentId}/points`);

export const adjustPoints = (storeId: number, studentId: number, body: { amount: number; memo: string }) =>
  apiRequest<StudentPoints>(`${base(storeId)}/students/${studentId}/points/adjust`, { method: 'POST', body });

export const exchangePoints = (storeId: number, studentId: number, itemId: number) =>
  apiRequest<Coupon>(`${base(storeId)}/students/${studentId}/exchanges`, { method: 'POST', body: { itemId } });

export const cancelExchangeCoupon = (storeId: number, studentId: number, couponId: number, reason: string) =>
  apiRequest<StudentPoints>(`${base(storeId)}/students/${studentId}/coupons/${couponId}/cancel`,
    { method: 'POST', body: { reason } });

export const getStudentClosings = (storeId: number) => apiRequest<StudentClosing[]>(`${base(storeId)}/student-closings`);

export const getStudentClosing = (storeId: number, month: string) =>
  apiRequest<StudentClosing>(`${base(storeId)}/student-closings/${month}`);

export const closeStudentMonth = (storeId: number, month: string) =>
  apiRequest<StudentClosing>(`${base(storeId)}/student-closings/${month}`, { method: 'POST' });

export const cancelStudentClosing = (storeId: number, month: string) =>
  apiRequest<StudentClosing>(`${base(storeId)}/student-closings/${month}`, { method: 'DELETE' });
