import { describe, expect, it } from 'vitest';
import type { RewardProgress } from '@/api/reward';
import {
  conditionInput, conditionLabel, couponLabel, failureLabel, progressMessage, withObjectParticle,
} from '@/lib/reward';

const perfect = (overrides: Partial<RewardProgress>): RewardProgress => ({
  ruleId: 1, type: 'PERFECT_ATTENDANCE', name: '개근 보상', couponName: '음료 1잔 무료', quantity: 1,
  status: 'ON_TRACK', minScheduleCount: 12, scheduleCount: 14, remainingSchedules: 8, failureDate: null,
  failureKind: null, minWorkMinutes: null, workMinutes: null, remainingMinutes: null,
  minCoverCount: null, coverCount: null, remainingCovers: null, ...overrides,
});

const hours = (overrides: Partial<RewardProgress>): RewardProgress => ({
  ruleId: 2, type: 'WORK_HOURS', name: '누적 근무 보상', couponName: '식사 1회 제공', quantity: 2,
  status: 'ON_TRACK', minScheduleCount: null, scheduleCount: null, remainingSchedules: null, failureDate: null,
  failureKind: null, minWorkMinutes: 80 * 60, workMinutes: 68 * 60, remainingMinutes: 12 * 60,
  minCoverCount: null, coverCount: null, remainingCovers: null, ...overrides,
});

describe('progressMessage: 개근', () => {
  it('유지 중이면 남은 일정', () => {
    expect(progressMessage(perfect({}), false)).toEqual({ headline: '개근 유지 중! 남은 일정 8회', detail: null, tone: 'good' });
  });

  it('놓쳤으면 다음 달 응원 + 짧은 사유', () => {
    expect(progressMessage(perfect({ status: 'MISSED', failureDate: '2030-12-03', failureKind: 'LATE' }), false)).toEqual({
      headline: '이번 달 개근은 아쉽게 놓쳤어요. 다음 달에 다시 도전해요!',
      detail: '12/3 지각',
      tone: 'missed',
    });
  });

  it('달이 끝나기 전 일정이 부족하면 필요한 일정 수와 지금 등록된 수 안내', () => {
    expect(progressMessage(perfect({ status: 'NOT_ELIGIBLE', scheduleCount: 5 }), false)).toEqual({
      headline: '이번 달 일정이 12회 이상이면 개근 보상을 받을 수 있어요 (지금 5회 등록됨)',
      detail: null,
      tone: 'info',
    });
  });

  it('달이 끝났는데 일정이 부족하면 대상 아님', () => {
    expect(progressMessage(perfect({ status: 'NOT_ELIGIBLE', scheduleCount: 5 }), true).headline)
      .toBe('이번 달 일정이 12회보다 적어서 개근 보상 대상이 아니에요');
  });
});

describe('progressMessage: 누적 근무', () => {
  it('남은 시간과 쿠폰 이름', () => {
    expect(progressMessage(hours({}), false).headline).toBe('12시간만 더 일하면 식사 1회 제공!');
    expect(progressMessage(hours({ remainingMinutes: 90 }), false).headline).toBe('1시간 30분만 더 일하면 식사 1회 제공!');
  });

  it('달성하면 받을 쿠폰 (조사 처리)', () => {
    expect(progressMessage(hours({ status: 'ACHIEVED', remainingMinutes: 0 }), false).headline)
      .toBe('달성! 마감 후 식사 1회 제공을 받을 수 있어요');
    expect(progressMessage(hours({ status: 'ACHIEVED', couponName: '음료 1잔 무료' }), false).headline)
      .toBe('달성! 마감 후 음료 1잔 무료를 받을 수 있어요');
  });
});

const cover = (overrides: Partial<RewardProgress>): RewardProgress => ({
  ruleId: 3, type: 'SHIFT_COVER', name: '대타 보상', couponName: '음료 1잔 무료', quantity: 1,
  status: 'ON_TRACK', minScheduleCount: null, scheduleCount: null, remainingSchedules: null, failureDate: null,
  failureKind: null, minWorkMinutes: null, workMinutes: null, remainingMinutes: null,
  minCoverCount: 3, coverCount: 2, remainingCovers: 1, ...overrides,
});

describe('대타 N회', () => {
  it('진행 카드: "대타 2/3회"와 남은 횟수', () => {
    expect(progressMessage(cover({}), false)).toEqual({
      headline: '대타 2/3회',
      detail: '받은 대타 근무를 1회 더 마치면 음료 1잔 무료!',
      tone: 'info',
    });
  });

  it('달성하면 받을 쿠폰', () => {
    expect(progressMessage(cover({ status: 'ACHIEVED', coverCount: 3, remainingCovers: 0 }), false).headline)
      .toBe('달성! 마감 후 음료 1잔 무료를 받을 수 있어요');
  });

  it('조건 문구와 저장 값 (유형에 맞는 값 하나만)', () => {
    expect(conditionLabel({ type: 'SHIFT_COVER', minScheduleCount: null, minWorkHours: null, minCoverCount: 3 }))
      .toBe('대타 3회 이상 (퇴근까지 마친 횟수)');
    const values = { minScheduleCount: 12, minWorkHours: 80, minCoverCount: 3 };
    expect(conditionInput('SHIFT_COVER', values)).toEqual({ minCoverCount: 3 });
    expect(conditionInput('PERFECT_ATTENDANCE', values)).toEqual({ minScheduleCount: 12 });
    expect(conditionInput('WORK_HOURS', values)).toEqual({ minWorkHours: 80 });
  });
});

describe('helpers', () => {
  it.each([
    ['음료 1잔 무료', '음료 1잔 무료를'],
    ['식사권', '식사권을'],
    ['쿠폰 1', '쿠폰 1을'],
    ['쿠폰 2', '쿠폰 2를'],
    ['Coffee', 'Coffee를'],
  ])('%s → %s', (word, expected) => {
    expect(withObjectParticle(word)).toBe(expected);
  });

  it('조건·쿠폰·사유 표시', () => {
    expect(conditionLabel({ type: 'PERFECT_ATTENDANCE', minScheduleCount: 12, minWorkHours: null }))
      .toBe('지각·조퇴·결근·미퇴근 0회 + 일정 12회 이상');
    expect(conditionLabel({ type: 'WORK_HOURS', minScheduleCount: null, minWorkHours: 80 })).toBe('실근무 80시간 이상');
    expect(couponLabel('음료 1잔 무료', 2)).toBe('음료 1잔 무료 × 2');
    expect(couponLabel('음료 1잔 무료', 1)).toBe('음료 1잔 무료');
    expect(failureLabel('2030-01-08', 'MISSING_CLOCK_OUT')).toBe('1/8 미퇴근');
  });
});
