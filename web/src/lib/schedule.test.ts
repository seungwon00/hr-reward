import { describe, expect, it } from 'vitest';
import {
  addDays, businessDate, dayLabel, seoulToday, shiftLabel, toShiftRange, weekDates, weekStartOf,
} from '@/lib/schedule';

describe('날짜 계산', () => {
  it('월·연 경계를 넘어 더하고 뺀다', () => {
    expect(addDays('2029-12-31', 1)).toBe('2030-01-01');
    expect(addDays('2030-01-07', -7)).toBe('2029-12-31');
    expect(addDays('2028-02-28', 1)).toBe('2028-02-29');
  });

  it.each([
    ['2030-01-07', '2030-01-07'], // 월요일
    ['2030-01-09', '2030-01-07'],
    ['2030-01-13', '2030-01-07'], // 일요일은 그 주의 마지막 날
    ['2030-01-01', '2029-12-31'],
  ])('%s의 주 시작 → %s', (date, monday) => {
    expect(weekStartOf(date)).toBe(monday);
  });

  it('한 주는 월~일 7일', () => {
    expect(weekDates('2030-01-07')).toEqual([
      '2030-01-07', '2030-01-08', '2030-01-09', '2030-01-10', '2030-01-11', '2030-01-12', '2030-01-13',
    ]);
    expect(dayLabel('2030-01-07')).toBe('1/7 (월)');
    expect(dayLabel('2030-01-13')).toBe('1/13 (일)');
  });

  it('서울 기준 오늘: UTC 15시 이후는 다음 날', () => {
    expect(seoulToday(new Date('2030-01-06T14:59:00Z'))).toBe('2030-01-06');
    expect(seoulToday(new Date('2030-01-06T15:00:00Z'))).toBe('2030-01-07');
  });
});

describe('근무 시각', () => {
  it('종료가 시작보다 늦으면 같은 날', () => {
    expect(toShiftRange('2030-01-07', '09:00', '18:00'))
      .toEqual({ startAt: '2030-01-07T09:00:00', endAt: '2030-01-07T18:00:00' });
  });

  it('종료가 시작과 같거나 이르면 다음 날 종료', () => {
    expect(toShiftRange('2030-01-13', '22:00', '06:00'))
      .toEqual({ startAt: '2030-01-13T22:00:00', endAt: '2030-01-14T06:00:00' });
    expect(toShiftRange('2030-01-07', '09:00', '09:00').endAt).toBe('2030-01-08T09:00:00');
  });

  it('야간 근무는 "익일"로 표시하고 시작한 날에 속한다', () => {
    expect(shiftLabel('2030-01-07T22:00:00', '2030-01-08T06:00:00')).toBe('22:00 ~ 익일 06:00');
    expect(shiftLabel('2030-01-07T09:00:00', '2030-01-07T18:00:00')).toBe('09:00 ~ 18:00');
    expect(businessDate('2030-01-07T22:00:00')).toBe('2030-01-07');
  });
});
