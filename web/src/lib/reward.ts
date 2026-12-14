import type { FailureKind, RewardProgress, RewardRuleType } from '@/api/reward';
import { hoursLabel } from '@/lib/schedule';

// 보상 규칙·진행 상황 문구

export const RULE_TYPE_LABEL: Record<RewardRuleType, string> = {
  PERFECT_ATTENDANCE: '개근',
  WORK_HOURS: '누적 근무',
  SHIFT_COVER: '대타 N회',
};

/** 새 규칙 기본값: 개근은 일정 12회(주 3일 × 4주) 이상 */
export const DEFAULT_MIN_SCHEDULE_COUNT = 12;
export const DEFAULT_MIN_WORK_HOURS = 80;
/** 최소 일정 수 상한. 분할 근무가 있으면 한 달 31회를 넘을 수 있다 (서버 RewardCondition.MAX_SCHEDULE_COUNT와 같게) */
export const MAX_MIN_SCHEDULE_COUNT = 100;
/** 대타 N회: 기본 3회, 1~31회 (서버 RewardCondition.MAX_COVER_COUNT와 같게) */
export const DEFAULT_MIN_COVER_COUNT = 3;
export const MAX_MIN_COVER_COUNT = 31;

/** 유형별 기본 이름. 새 규칙에서 이름을 손대지 않았으면 유형을 바꿀 때 따라간다 */
export const DEFAULT_RULE_NAME: Record<RewardRuleType, string> = {
  PERFECT_ATTENDANCE: '개근 보상',
  WORK_HOURS: '누적 근무 보상',
  SHIFT_COVER: '대타 보상',
};

interface RuleCondition {
  type: RewardRuleType;
  minScheduleCount: number | null;
  minWorkHours: number | null;
  minCoverCount?: number | null;
}

/** 규칙 조건 한 줄: "지각·조퇴·결근·미퇴근 0회 + 일정 12회 이상" / "실근무 80시간 이상" / "대타 3회 이상 (퇴근까지 마친 횟수)" */
export function conditionLabel(rule: RuleCondition) {
  switch (rule.type) {
    case 'PERFECT_ATTENDANCE':
      return `지각·조퇴·결근·미퇴근 0회 + 일정 ${rule.minScheduleCount}회 이상`;
    case 'WORK_HOURS':
      return `실근무 ${rule.minWorkHours}시간 이상`;
    case 'SHIFT_COVER':
      return `대타 ${rule.minCoverCount}회 이상 (퇴근까지 마친 횟수)`;
  }
}

/** 저장 요청의 조건 값: 유형에 맞는 값 하나만 보낸다 (서버가 다른 유형의 값을 거절한다) */
export function conditionInput(type: RewardRuleType, values: {
  minScheduleCount: number | null;
  minWorkHours: number | null;
  minCoverCount: number | null;
}) {
  switch (type) {
    case 'PERFECT_ATTENDANCE':
      return { minScheduleCount: values.minScheduleCount ?? undefined };
    case 'WORK_HOURS':
      return { minWorkHours: values.minWorkHours ?? undefined };
    case 'SHIFT_COVER':
      return { minCoverCount: values.minCoverCount ?? undefined };
  }
}

/** "음료 1잔 무료 × 2" (1장이면 이름만) */
export const couponLabel = (name: string, quantity: number) => (quantity > 1 ? `${name} × ${quantity}` : name);

// 숫자를 한국어로 읽었을 때 받침이 있는지: 0 영, 1 일, 3 삼, 6 육, 7 칠, 8 팔
const DIGIT_WITH_FINAL = new Set(['0', '1', '3', '6', '7', '8']);

/** 목적격 조사: "음료 1잔 무료를", "식사권을" */
export function withObjectParticle(word: string): string {
  const last = word.trim().slice(-1);
  const code = last.charCodeAt(0);
  let hasFinal = false;
  if (code >= 0xac00 && code <= 0xd7a3) hasFinal = (code - 0xac00) % 28 !== 0;
  else if (/[0-9]/.test(last)) hasFinal = DIGIT_WITH_FINAL.has(last);
  return `${word}${hasFinal ? '을' : '를'}`;
}

const FAILURE_LABEL: Record<FailureKind, string> = {
  ABSENT: '결근',
  MISSING_CLOCK_OUT: '미퇴근',
  LATE: '지각',
  EARLY_LEAVE: '조퇴',
};

/** "12/3 지각" */
export function failureLabel(date: string, kind: FailureKind): string {
  const [, m, d] = date.split('-').map(Number);
  return `${m}/${d} ${FAILURE_LABEL[kind]}`;
}

/**
 * 진행 상황 카드 문구. tone: 강조 색 (달성·유지 / 아쉬움 / 안내)
 * monthEnded: 달이 끝났는지. 끝나기 전에는 일정이 더 잡힐 수 있어서 일정 부족을 "대상 아님"으로 단정하지 않는다
 */
export function progressMessage(p: RewardProgress, monthEnded: boolean): { headline: string; detail: string | null; tone: 'good' | 'missed' | 'info' } {
  if (p.type === 'PERFECT_ATTENDANCE') {
    switch (p.status) {
      case 'MISSED':
        return {
          headline: '이번 달 개근은 아쉽게 놓쳤어요. 다음 달에 다시 도전해요!',
          detail: p.failureDate && p.failureKind ? failureLabel(p.failureDate, p.failureKind) : null,
          tone: 'missed',
        };
      case 'NOT_ELIGIBLE':
        return {
          headline: monthEnded
            ? `이번 달 일정이 ${p.minScheduleCount}회보다 적어서 개근 보상 대상이 아니에요`
            : `이번 달 일정이 ${p.minScheduleCount}회 이상이면 개근 보상을 받을 수 있어요 (지금 ${p.scheduleCount ?? 0}회 등록됨)`,
          detail: null,
          tone: 'info',
        };
      default:
        return { headline: `개근 유지 중! 남은 일정 ${p.remainingSchedules ?? 0}회`, detail: null, tone: 'good' };
    }
  }
  if (p.status === 'ACHIEVED') {
    return { headline: `달성! 마감 후 ${withObjectParticle(p.couponName)} 받을 수 있어요`, detail: null, tone: 'good' };
  }
  if (p.type === 'SHIFT_COVER') {
    return {
      headline: `대타 ${p.coverCount ?? 0}/${p.minCoverCount ?? 0}회`,
      detail: `받은 대타 근무를 ${p.remainingCovers ?? 0}회 더 마치면 ${p.couponName}!`,
      tone: 'info',
    };
  }
  return {
    headline: `${hoursLabel(p.remainingMinutes ?? 0)}만 더 일하면 ${p.couponName}!`,
    detail: `지금까지 ${hoursLabel(p.workMinutes ?? 0)} / 목표 ${hoursLabel(p.minWorkMinutes ?? 0)}`,
    tone: 'info',
  };
}
