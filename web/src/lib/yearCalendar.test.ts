import { describe, expect, it } from 'vitest';
import { clampYear, holidayWorkDays, monthsOf, workLevel, yearBounds, yearOf } from '@/lib/yearCalendar';

describe('yearOf', () => {
  it('네 자리 숫자이고 범위 안이면 그 해, 아니면 기본값', () => {
    expect(yearOf('2027', 2026)).toBe(2027);
    expect(yearOf(null, 2026)).toBe(2026);
    expect(yearOf('abc', 2026)).toBe(2026);
    expect(yearOf('1999', 2026)).toBe(2026);
    expect(yearOf('20270', 2026)).toBe(2026);
  });
});

describe('yearBounds', () => {
  it('◀는 매장을 만든 해, ▶는 공휴일 데이터 마지막 해', () => {
    expect(yearBounds(2024, 2027, 2026, 2026)).toEqual({ min: 2024, max: 2027 });
  });

  it('모르면 지금 보는 해·올해로 막고, 끝이 시작보다 앞이면 시작에 맞춘다', () => {
    expect(yearBounds(null, null, 2026, 2026)).toEqual({ min: 2026, max: 2026 });
    expect(yearBounds(2028, 2027, 2028, 2026)).toEqual({ min: 2028, max: 2028 });
  });

  it('범위 밖 연도는 끝으로 맞춘다', () => {
    expect(clampYear(2030, { min: 2024, max: 2027 })).toBe(2027);
    expect(clampYear(2020, { min: 2024, max: 2027 })).toBe(2024);
  });
});

describe('근무량 단계와 공휴일 근무', () => {
  it('0 / 1~2 / 3 이상', () => {
    expect([0, 1, 2, 3, 9].map(workLevel)).toEqual(['none', 'low', 'low', 'high', 'high']);
  });

  it('근무한 날 중 공휴일만 센다', () => {
    const holidays = [
      { date: '2026-12-25', name: '기독탄신일', substitute: false },
      { date: '2026-10-05', name: '대체공휴일(개천절)', substitute: true },
    ];
    expect(holidayWorkDays(['2026-12-25', '2026-10-05', '2026-12-24'], holidays)).toBe(2);
  });

  it('1~12월', () => {
    expect(monthsOf(2026)).toHaveLength(12);
    expect(monthsOf(2026)[0]).toBe('2026-01');
    expect(monthsOf(2026)[11]).toBe('2026-12');
  });
});
