import { describe, expect, it } from 'vitest';
import { previousMonth, ruleSummary, signedPoints } from '@/lib/studentPoints';

describe('학생 포인트 문구', () => {
  it('규칙 설명', () => {
    expect(ruleSummary({ metric: 'ATTENDANCE_DAYS', threshold: 10, period: 'MONTH', points: 100 }))
      .toBe('출석 10번마다 100점 · 달마다 새로');
    expect(ruleSummary({ metric: 'ATTENDANCE_DAYS', threshold: 30, period: 'ALL', points: 500 }))
      .toBe('출석 30번마다 500점 · 누적');
    expect(ruleSummary({ metric: 'PERFECT_MONTH', threshold: 1, period: 'MONTH', points: 300 }))
      .toBe('한 달 개근하면 300점 · 월 마감 때');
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
