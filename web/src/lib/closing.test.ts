import { describe, expect, it } from 'vitest';
import type { ClosedPeriod, MemberSummary } from '@/api/closing';
import { dateTimeLabel, isClosedDate, totalMissingClockOuts } from '@/lib/closing';

const JANUARY: ClosedPeriod = {
  yearMonth: '2030-01', periodStart: '2030-01-01', periodEnd: '2030-01-31', closedAt: '2030-02-01T07:00:00',
};

const summary = (missingClockOutCount: number): MemberSummary => ({
  memberId: 1, memberName: '직원', memberStatus: 'ACTIVE', scheduleCount: 0, workDayCount: 0, workMinutes: 0,
  lateCount: 0, earlyLeaveCount: 0, absentCount: 0, missingClockOutCount, unscheduledCount: 0,
  swapSentCount: 0, swapTakenCount: 0, swapCoveredCount: 0,
});

describe('isClosedDate', () => {
  it.each([
    ['2029-12-31', false],
    ['2030-01-01', true],
    ['2030-01-31', true], // 말일 포함
    ['2030-02-01', false],
  ])('%s → %s', (date, expected) => {
    expect(isClosedDate(date, [JANUARY])).toBe(expected);
  });

  it('마감이 없으면 false', () => {
    expect(isClosedDate('2030-01-15', [])).toBe(false);
  });
});

describe('totalMissingClockOuts', () => {
  it('직원별 미퇴근을 더한다', () => {
    expect(totalMissingClockOuts([summary(1), summary(0), summary(2)])).toBe(3);
    expect(totalMissingClockOuts([])).toBe(0);
  });
});

describe('dateTimeLabel', () => {
  it('날짜와 시:분', () => {
    expect(dateTimeLabel('2030-02-01T07:05:30')).toBe('2/1 (금) 07:05');
  });
});
