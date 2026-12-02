import { describe, expect, it } from 'vitest';
import {
  addDays, breakLabel, businessDate, dayLabel, hoursLabel, isBreakBelowLegalMinimum, isWeeklyHolidayAllowanceEligible,
  legalMinimumBreakMinutes, requiredBreakForWork, scheduleLabel, seoulToday, shiftLabel, shiftMinutes, toShiftRange, totalWorkMinutes,
  weekDates, weekStartOf,
} from '@/lib/schedule';

describe('근무시간 합계', () => {
  it('근무 길이는 야간 근무도 날짜를 넘어 계산한다', () => {
    expect(shiftMinutes('2030-01-07T09:00:00', '2030-01-07T18:00:00')).toBe(540);
    expect(shiftMinutes('2030-01-07T22:00:00', '2030-01-08T06:00:00')).toBe(480);
    expect(shiftMinutes('2030-01-07T09:30:00', '2030-01-07T10:00:00')).toBe(30);
  });

  it('합계는 휴게시간을 뺀 실근무 시간을 더한다', () => {
    expect(totalWorkMinutes([])).toBe(0);
    expect(totalWorkMinutes([{ workMinutes: 420 }, { workMinutes: 450 }])).toBe(870);
  });

  it('휴게시간을 빼면 주휴 대상에서 빠질 수 있다', () => {
    // 4시간 30분 근무 × 4일 = 18시간이지만, 휴게 30분씩 빼면 16시간 → 여전히 대상
    // 4시간 근무 × 4일 = 16시간이지만, 휴게 30분씩 빼면 14시간 → 대상 아님
    expect(isWeeklyHolidayAllowanceEligible(totalWorkMinutes(Array(4).fill({ workMinutes: 240 })))).toBe(true);
    expect(isWeeklyHolidayAllowanceEligible(totalWorkMinutes(Array(4).fill({ workMinutes: 210 })))).toBe(false);
  });

  it.each([
    [0, '0시간'],
    [30, '30분'],
    [900, '15시간'],
    [450, '7시간 30분'],
  ])('%s분 → %s', (minutes, label) => {
    expect(hoursLabel(minutes)).toBe(label);
  });

  it('주 15시간 이상이면 주휴 대상', () => {
    expect(isWeeklyHolidayAllowanceEligible(14 * 60 + 59)).toBe(false);
    expect(isWeeklyHolidayAllowanceEligible(15 * 60)).toBe(true);
  });
});

describe('휴게시간', () => {
  it.each([
    [0, 0],
    [239, 0],
    [240, 30], // 4시간
    [480, 30], // 8시간: 30분 빼면 실근무 7시간 30분
    [509, 30], // 8시간 29분: 실근무 7시간 59분
    [510, 60], // 8시간 30분: 30분만 빼면 실근무 8시간 → 1시간 필요
    [720, 60],
  ])('근무 길이 %s분 → 기본 휴게 %s분', (shift, minimum) => {
    expect(legalMinimumBreakMinutes(shift)).toBe(minimum);
  });

  it.each([
    [239, 0],
    [240, 30],
    [479, 30],
    [480, 60],
  ])('실근무 %s분 → 필요한 휴게 %s분', (work, required) => {
    expect(requiredBreakForWork(work)).toBe(required);
  });

  it.each([
    // [근무 길이, 휴게, 경고]
    [480, 30, false], // 09:00~17:00, 휴게 30분 → 실근무 7.5시간, 적법
    [480, 0, true],   // 8시간 무휴게
    [240, 0, true],   // 4시간 무휴게
    [240, 30, false],
    [239, 0, false],  // 4시간 미만
    [509, 30, false], // 실근무 7시간 59분
    [510, 30, true],  // 실근무 8시간인데 30분
    [510, 60, false],
  ])('근무 %s분 · 휴게 %s분 → 경고 %s', (shift, rest, warn) => {
    expect(isBreakBelowLegalMinimum(shift, rest)).toBe(warn);
  });

  // 실근무 경계: 정확히 4시간·8시간이면 해당 단계가 적용된다(>=), 1분 모자라면 적용되지 않는다
  it.each([
    // [근무 길이, 휴게, 실근무, 경고]
    [260, 20, 240, true],  // 실근무 정확히 4시간 → 30분 필요, 20분이라 경고
    [259, 20, 239, false], // 실근무 3시간 59분 → 휴게 의무 없음
    [511, 31, 480, true],  // 8시간 31분 근무 · 휴게 31분 → 실근무 정확히 8시간 → 1시간 필요, 경고
    [510, 31, 479, false], // 실근무 7시간 59분 → 30분 단계만 적용, 31분이라 적법
    [512, 32, 480, true],  // 실근무 정확히 8시간
    [511, 32, 479, false], // 8시간 31분 근무 · 휴게 32분 → 실근무 7시간 59분
  ])('근무 %s분 · 휴게 %s분 (실근무 %s분) → 경고 %s', (shift, rest, work, warn) => {
    expect(shift - rest).toBe(work);
    expect(isBreakBelowLegalMinimum(shift, rest)).toBe(warn);
  });

  it('기본값으로 넣은 휴게시간은 경고 대상이 아니다', () => {
    for (let shift = 1; shift <= 24 * 60; shift++) {
      expect(isBreakBelowLegalMinimum(shift, legalMinimumBreakMinutes(shift))).toBe(false);
    }
  });

  it('휴게시간을 함께 표시한다', () => {
    expect(breakLabel(0)).toBeNull();
    expect(breakLabel(60)).toBe('휴게 1시간');
    expect(breakLabel(30)).toBe('휴게 30분');
    expect(scheduleLabel({ startAt: '2030-01-07T10:00:00', endAt: '2030-01-07T18:00:00', breakMinutes: 60 }))
      .toBe('10:00 ~ 18:00 · 휴게 1시간');
    expect(scheduleLabel({ startAt: '2030-01-07T22:00:00', endAt: '2030-01-08T02:00:00', breakMinutes: 0 }))
      .toBe('22:00 ~ 익일 02:00');
  });
});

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
