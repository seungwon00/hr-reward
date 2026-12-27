import { describe, expect, it } from 'vitest';
import type { NextItem } from '@/api/studentPoints';
import {
  LEDGER_TYPE_LABEL, nearestProgress, nextGoalText, previousMonth, progressText, ruleCycle, ruleTitle, signedPoints,
} from '@/lib/studentPoints';

const item = (over: Partial<NextItem> = {}): NextItem => ({
  itemName: '간식 1개', iconKey: 'SNACK', price: 20, pointsLeft: 10, attendancesLeft: 1, ...over,
});

describe('학생 포인트 문구', () => {
  it('포인트 규칙은 이름 대신 내용으로: 받는 건 포인트', () => {
    expect(ruleTitle({ metric: 'ATTENDANCE_DAYS', threshold: 3, points: 10 })).toBe('출석 3번마다 +10점');
    expect(ruleTitle({ metric: 'PERFECT_MONTH', threshold: 1, points: 50 })).toBe('한 달 개근 +50점');
    expect(ruleTitle({ metric: 'ATTENDANCE_DAYS', threshold: 10, points: 1000 })).toBe('출석 10번마다 +1,000점');
  });

  it('규칙 보조 설명: 언제 세는지', () => {
    expect(ruleCycle({ metric: 'ATTENDANCE_DAYS', period: 'MONTH' })).toBe('달마다 새로 세요');
    expect(ruleCycle({ metric: 'ATTENDANCE_DAYS', period: 'ALL' })).toBe('계속 누적해서 세요');
    expect(ruleCycle({ metric: 'PERFECT_MONTH', period: 'MONTH' })).toBe('월 마감 때 적립');
  });

  it('규칙 진행: 이름 없이 내용 + 남은 횟수', () => {
    expect(progressText({ threshold: 3, points: 10, remaining: 2 })).toBe('출석 3번마다 +10점 · 2번 더');
  });

  it('출석 적립 내역 이름은 "출석 포인트" (용어 정리)', () => {
    expect(LEDGER_TYPE_LABEL.EARN_RULE).toBe('출석 포인트');
  });

  describe('다음 목표 안내', () => {
    it('이미 바꿀 수 있는 상품이 있으면 그 상품', () => {
      expect(nextGoalText(item({ pointsLeft: 0, attendancesLeft: null }), null)).toBe('간식 1개로 바꿀 수 있어요!');
      expect(nextGoalText(item({ itemName: '연필', pointsLeft: 0, attendancesLeft: null }), null)).toBe('연필로 바꿀 수 있어요!');
      expect(nextGoalText(item({ itemName: '공책', pointsLeft: 0, attendancesLeft: null }), null)).toBe('공책으로 바꿀 수 있어요!');
    });

    it('아직이면 가장 가까운 상품까지 남은 점수와 대략 출석 횟수', () => {
      expect(nextGoalText(item(), { remaining: 2, points: 10 })).toBe('간식 1개까지 10점 남았어요 (출석 약 1번)');
      expect(nextGoalText(item({ pointsLeft: 1200, attendancesLeft: 90 }), null)).toBe('간식 1개까지 1,200점 남았어요 (출석 약 90번)');
    });

    it('출석 환산을 못 하면 점수만', () => {
      expect(nextGoalText(item({ attendancesLeft: null }), null)).toBe('간식 1개까지 10점 남았어요');
    });

    it('상품이 하나도 없으면 규칙 기준 (이름 대신 받는 포인트)', () => {
      expect(nextGoalText(null, { remaining: 2, points: 10 })).toBe('+10점까지 2번 남았어요');
      expect(nextGoalText(null, null)).toBeNull();
    });

    it('규칙 중 다음 적립이 가장 가까운 것', () => {
      const p = (ruleId: number, remaining: number) => ({
        ruleId, name: '', iconKey: null, threshold: 10, period: 'MONTH' as const, points: 10, count: 0, remaining,
      });
      expect(nearestProgress([p(1, 5), p(2, 2), p(3, 2)])?.ruleId).toBe(2);
      expect(nearestProgress([])).toBeNull();
    });
  });

  it('부호 붙인 포인트', () => {
    expect(signedPoints(1200)).toBe('+1,200');
    expect(signedPoints(-50)).toBe('−50');
  });

  it('마감할 달은 지난달 (1월이면 작년 12월)', () => {
    expect(previousMonth('2027-04-01')).toBe('2027-03');
    expect(previousMonth('2027-01-15')).toBe('2026-12');
  });
});
