import type { LedgerType, NextItem, RewardRule, RuleProgress } from '@/api/studentPoints';
import { josa } from '@/lib/orgTerms';

// 학생 포인트 화면 공통 문구

type RuleContent = Pick<RewardRule, 'metric' | 'threshold' | 'points'>;

/** 포인트 규칙은 이름 대신 내용으로 보인다: "출석 3번마다 +10점" / "한 달 개근 +50점". 이름을 비우면 이 문구가 이름이 된다 */
export function ruleTitle(rule: RuleContent): string {
  const points = rule.points.toLocaleString();
  if (rule.metric === 'PERFECT_MONTH') return `한 달 개근 +${points}점`;
  return `출석 ${rule.threshold.toLocaleString()}번마다 +${points}점`;
}

/** 규칙 보조 설명: 언제 세고 언제 쌓이는지 */
export function ruleCycle(rule: Pick<RewardRule, 'metric' | 'period'>): string {
  if (rule.metric === 'PERFECT_MONTH') return '월 마감 때 적립';
  return rule.period === 'MONTH' ? '달마다 새로 세요' : '계속 누적해서 세요';
}

/** 출석 규칙 하나의 진행: "출석 3번마다 +10점 · 2번 더" */
export const progressText = (p: Pick<RuleProgress, 'threshold' | 'points' | 'remaining'>) =>
  `${ruleTitle({ metric: 'ATTENDANCE_DAYS', threshold: p.threshold, points: p.points })} · ${p.remaining}번 더`;

/**
 * 다음 목표 안내 (태블릿 결과·보호자 자녀 포인트·학생 포인트 상세가 같은 문구).
 * 교환 상품 기준: "간식 1개로 바꿀 수 있어요!" / "간식 1개까지 10점 남았어요 (출석 약 1번)" (환산 못 하면 점수만).
 * 켜진 상품이 없으면 가장 가까운 규칙 기준 "+10점까지 2번 남았어요". 둘 다 없으면 null
 */
export function nextGoalText(nextItem: NextItem | null, nextReward: { remaining: number; points: number } | null): string | null {
  if (nextItem) {
    if (nextItem.pointsLeft <= 0) return `${josa(nextItem.itemName, '으로')} 바꿀 수 있어요!`;
    const estimate = nextItem.attendancesLeft ? ` (출석 약 ${nextItem.attendancesLeft}번)` : '';
    return `${nextItem.itemName}까지 ${nextItem.pointsLeft.toLocaleString()}점 남았어요${estimate}`;
  }
  if (nextReward) return `+${nextReward.points.toLocaleString()}점까지 ${nextReward.remaining}번 남았어요`;
  return null;
}

/** 규칙별 진행 중 다음 적립이 가장 가까운 것 (보호자·학생 상세의 상품 없을 때 안내) */
export const nearestProgress = (progress: RuleProgress[]): RuleProgress | null =>
  progress.reduce<RuleProgress | null>((best, p) => (best === null || p.remaining < best.remaining ? p : best), null);

export const LEDGER_TYPE_LABEL: Record<LedgerType, string> = {
  EARN_RULE: '출석 포인트',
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
