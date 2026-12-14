import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Schedule } from '@/api/schedule';
import {
  boardRange, clampWeeks, EXPANDED_WEEKS_KEY, expandedWeekStarts, maxExpandWeeks, monthOfWeek, monthWorkMinutes,
  nearestWeekCount, readExpandedWeeks, weekWorkMinutes, writeExpandedWeeks,
} from '@/lib/scheduleExpand';
import { stubWebStorage } from '@/test/memoryStorage';

// 2026년 12월: 1일 화요일, 31일 목요일. 월요일은 11/30, 12/7, 12/14, 12/21, 12/28

const schedule = (memberId: number, startAt: string, workMinutes: number): Schedule => ({
  scheduleId: Math.random(), memberId, memberName: '직원', startAt, endAt: startAt, breakMinutes: 0, workMinutes, swap: null,
});

describe('monthOfWeek', () => {
  it.each([
    ['2026-11-30', '2026-12'], // 목요일 12/3
    ['2026-12-28', '2026-12'], // 목요일 12/31
    ['2026-11-23', '2026-11'],
    ['2027-01-04', '2027-01'],
  ])('%s 주 → %s', (weekStart, month) => {
    expect(monthOfWeek(weekStart)).toBe(month);
  });
});

describe('maxExpandWeeks', () => {
  it.each([
    ['2026-11-30', 5], // 12월 첫 주 → 12/28 주까지
    ['2026-12-07', 4],
    ['2026-12-28', 1], // 달의 마지막 주
    ['2026-11-23', 1], // 11월 마지막 주 (11/30 주는 12월)
  ])('%s 주부터 최대 %i주', (weekStart, max) => {
    expect(maxExpandWeeks(weekStart)).toBe(max);
  });
});

describe('clampWeeks', () => {
  it('1 ~ 최대 사이로 맞춘다', () => {
    expect(clampWeeks(0, 4)).toBe(1);
    expect(clampWeeks(3, 4)).toBe(3);
    expect(clampWeeks(6, 4)).toBe(4);
  });
});

describe('expandedWeekStarts', () => {
  it('한 주씩 이어지는 월요일', () => {
    expect(expandedWeekStarts('2026-12-07', 3)).toEqual(['2026-12-07', '2026-12-14', '2026-12-21']);
  });
});

describe('boardRange', () => {
  it('그 달 1일이 속한 주 월요일 ~ 말일이 속한 주 일요일 (42일 이하)', () => {
    expect(boardRange('2026-12-14')).toEqual({ from: '2026-11-30', to: '2027-01-03' });
    // 달을 걸친 주도 목요일의 달 기준
    expect(boardRange('2026-11-30')).toEqual({ from: '2026-11-30', to: '2027-01-03' });
    // 2027년 2월: 1일 월요일 → 4주
    expect(boardRange('2027-02-08')).toEqual({ from: '2027-02-01', to: '2027-02-28' });
  });
});

describe('weekWorkMinutes / monthWorkMinutes', () => {
  const schedules = [
    schedule(1, '2026-11-30T09:00:00', 480), // 12월 주에 속하지만 11월 근무
    schedule(1, '2026-12-01T22:00:00', 480), // 야간 근무도 시작한 날
    schedule(1, '2026-12-07T09:00:00', 300),
    schedule(2, '2026-12-01T09:00:00', 600),
  ];

  it('주별 합계는 그 주 월~일에 시작한 근무만', () => {
    expect(weekWorkMinutes(schedules, 1, '2026-11-30')).toBe(960);
    expect(weekWorkMinutes(schedules, 1, '2026-12-07')).toBe(300);
    expect(weekWorkMinutes(schedules, 2, '2026-12-07')).toBe(0);
  });

  it('달 합계는 그 달에 시작한 근무만', () => {
    expect(monthWorkMinutes(schedules, 1, '2026-12')).toBe(780);
    expect(monthWorkMinutes(schedules, 1, '2026-11')).toBe(480);
  });
});

describe('nearestWeekCount', () => {
  const heights = [200, 400, 600];
  it.each([
    [150, 1],
    [290, 1],
    [310, 2],
    [300, 1], // 같은 거리면 적은 쪽
    [900, 3],
  ])('높이 %i → %i주', (height, weeks) => {
    expect(nearestWeekCount(heights, height)).toBe(weeks);
  });
});

describe('expanded weeks storage', () => {
  beforeEach(() => {
    stubWebStorage();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('저장한 값이 없으면 1주', () => {
    expect(readExpandedWeeks()).toBe(1);
  });

  it('저장한 주 수를 읽는다', () => {
    writeExpandedWeeks(3);
    expect(readExpandedWeeks()).toBe(3);
  });

  it.each(['0', '7', '2.5', 'abc'])('이상한 값(%s)이면 1주', (value) => {
    localStorage.setItem(EXPANDED_WEEKS_KEY, value);
    expect(readExpandedWeeks()).toBe(1);
  });

  it('localStorage가 없거나 예외를 던져도 1주로 동작한다', () => {
    vi.stubGlobal('localStorage', undefined);
    expect(readExpandedWeeks()).toBe(1);
    expect(() => writeExpandedWeeks(2)).not.toThrow();

    const blocked = () => {
      throw new DOMException('denied', 'SecurityError');
    };
    vi.stubGlobal('localStorage', { getItem: blocked, setItem: blocked, removeItem: blocked });
    expect(readExpandedWeeks()).toBe(1);
    expect(() => writeExpandedWeeks(2)).not.toThrow();
  });
});
