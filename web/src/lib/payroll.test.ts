import { describe, expect, it } from 'vitest';
import type { PayLine } from '@/api/payroll';
import {
  closingWarningMessage, deductionNote, lineFormula, lineNote, minutesLabel, NOTES, payDayLabel, percentLabel, periodLabel,
  sumLines, wonLabel,
} from '@/lib/payroll';

const line = (overrides: Partial<PayLine>): PayLine => ({
  item: 'BASE', minutes: null, hourlyWage: null, multiplier: null, base: null, rate: null, amount: 0, note: '',
  ...overrides,
});

describe('급여 표기', () => {
  it('금액은 천 단위 쉼표 + 원', () => {
    expect(wonLabel(149700)).toBe('149,700원');
    expect(wonLabel(0)).toBe('0원');
  });

  it('시간은 "N시간 M분", 주휴처럼 소수 분은 버린다', () => {
    expect(minutesLabel(840)).toBe('14시간');
    expect(minutesLabel(270)).toBe('4시간 30분');
    expect(minutesLabel(239.8)).toBe('3시간 59분');
  });

  it('지급일: 다음 달 10일 / 그 달 25일 / 31일은 말일', () => {
    expect(payDayLabel({ payDay: 10, payMonthOffset: 1 })).toBe('다음 달 10일');
    expect(payDayLabel({ payDay: 25, payMonthOffset: 0 })).toBe('그 달 25일');
    expect(payDayLabel({ payDay: 31, payMonthOffset: 1 })).toBe('다음 달 말일');
  });

  it('기간·요율', () => {
    expect(periodLabel('2026-12-01', '2026-12-31')).toBe('2026년 12월 1일 ~ 12월 31일');
    expect(percentLabel(0.03)).toBe('3%');
    expect(percentLabel(0.0475)).toBe('4.75%');
    expect(percentLabel(0.1314)).toBe('13.14%');
  });
});

describe('계산 방법 줄', () => {
  it('지급 줄은 시간 수 × 시급 (× 배율), 공제 줄은 기준 금액 × 요율', () => {
    expect(lineFormula(line({ minutes: 840, hourlyWage: 10320, multiplier: 1 }))).toBe('14시간 × 10,320원');
    expect(lineFormula(line({ item: 'NIGHT', minutes: 120, hourlyWage: 10320, multiplier: 0.5 })))
      .toBe('2시간 × 10,320원 × 0.5');
    expect(lineFormula(line({ item: 'INCOME_TAX', base: 154800, rate: 0.03 }))).toBe('154,800원 × 3%');
  });

  it('근거가 계산과 같으면 빈 칸', () => {
    expect(lineNote(line({ minutes: 840, hourlyWage: 10320, multiplier: 1, note: '14시간 × 10,320원' }))).toBe('');
    expect(lineNote(line({ item: 'INCOME_TAX', base: 154800, rate: 0.03, note: '지급 총액 × 3%' }))).toBe('지급 총액 × 3%');
  });

  it('같은 항목 줄 금액을 더한다 (시급이 바뀐 달은 줄이 둘)', () => {
    const lines = [
      line({ item: 'BASE', amount: 20640 }), line({ item: 'BASE', amount: 22000 }),
      line({ item: 'HOLIDAY', amount: 1000 }), line({ item: 'HOLIDAY_OVER8', amount: 500 }),
    ];
    expect(sumLines(lines, ['BASE'])).toBe(42640);
    expect(sumLines(lines, ['HOLIDAY', 'HOLIDAY_OVER8'])).toBe(1500);
  });
});

describe('안내 문구', () => {
  it('3.3%·4대보험을 고르면 안내, 공제 없음은 없음', () => {
    expect(deductionNote('BUSINESS_INCOME')).toBe(NOTES.businessIncome);
    expect(deductionNote('BUSINESS_INCOME')).toContain('근로소득(4대보험)');
    expect(deductionNote('SOCIAL_INSURANCE')).toContain('근사치');
    expect(deductionNote('NONE')).toBeNull();
  });

  it('휴게 위치·주 15시간 안내', () => {
    expect(NOTES.breakPlacement).toBe('휴게는 가산 없는 시간에 쉰 것으로 계산해요.');
    expect(NOTES.weekly15Hours).toContain('4주 평균');
  });

  it('마감 화면 급여 경고', () => {
    const w = { memberId: 7, memberName: '김직원', count: null, blocking: false };
    expect(closingWarningMessage({ ...w, code: 'MISSING_CLOCK_OUT_ESTIMATED', count: 2 }))
      .toBe('김직원님: 퇴근 누락 2건은 일정대로 추정해 확정돼요.');
    expect(closingWarningMessage({ ...w, code: 'WAGE_NOT_SET' })).toContain('명세서를 만들지 않아요');
    expect(closingWarningMessage({ ...w, code: 'BELOW_MINIMUM_WAGE' })).toBe('김직원님: 최저임금보다 낮은 시급이 있어요.');
    expect(closingWarningMessage({ code: 'WORKFORCE_SIZE_NOT_SET', memberId: null, memberName: null, count: null, blocking: true }))
      .toContain('마감할 수 있어요');
  });
});
