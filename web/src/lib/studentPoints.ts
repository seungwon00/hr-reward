import type { LedgerType, RewardRule } from '@/api/studentPoints';

// 학생 포인트 화면 공통 문구

/** "출석 10번마다 100점 · 달마다" / "개근하면 300점 · 월 마감 때" */
export function ruleSummary(rule: Pick<RewardRule, 'metric' | 'threshold' | 'period' | 'points'>): string {
  if (rule.metric === 'PERFECT_MONTH') return `한 달 개근하면 ${rule.points}점 · 월 마감 때`;
  return `출석 ${rule.threshold}번마다 ${rule.points}점 · ${rule.period === 'MONTH' ? '달마다 새로' : '누적'}`;
}

export const LEDGER_TYPE_LABEL: Record<LedgerType, string> = {
  EARN_RULE: '출석 보상',
  EARN_MANUAL: '직접 지급',
  ADJUST: '직접 차감',
  SPEND_EXCHANGE: '교환',
  REVERSAL: '취소',
};

/** +100 / −50 */
export const signedPoints = (amount: number) => `${amount > 0 ? '+' : '−'}${Math.abs(amount).toLocaleString()}`;

/** 마감할 수 있는 가장 최근 달 (지난달) */
export function previousMonth(today: string): string {
  const [y, m] = today.split('-').map(Number);
  return m === 1 ? `${y - 1}-12` : `${y}-${String(m - 1).padStart(2, '0')}`;
}
