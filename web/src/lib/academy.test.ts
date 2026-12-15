import { describe, expect, it } from 'vitest';
import type { AcademyClass, ClassSchedule } from '@/api/academy';
import {
  gradeLabel, isoDayOf, retentionLabel, schedulesOn, slotsError, slotsFromSchedules, timetableSummary, todaysClasses,
} from '@/lib/academy';

const schedule = (over: Partial<ClassSchedule>): ClassSchedule => ({
  scheduleId: 1, dayOfWeek: 1, startTime: '15:00:00', endTime: '16:30:00', validFrom: '2027-03-01', validTo: null, ...over,
});

describe('요일·학년', () => {
  it('ISO 요일 (월 = 1, 일 = 7)', () => {
    expect(isoDayOf('2027-03-01')).toBe(1);
    expect(isoDayOf('2027-03-07')).toBe(7);
  });
  it('학년 이름', () => {
    expect(gradeLabel('E3')).toBe('초3');
    expect(gradeLabel('H1')).toBe('고1');
  });
});

describe('schedulesOn / todaysClasses', () => {
  const rows = [
    schedule({ scheduleId: 1, dayOfWeek: 1, startTime: '17:00:00', endTime: '18:00:00' }),
    schedule({ scheduleId: 2, dayOfWeek: 1, startTime: '15:00:00', endTime: '16:00:00', validTo: '2027-03-07' }),
    schedule({ scheduleId: 3, dayOfWeek: 3 }),
  ];

  it('요일과 유효 기간이 맞는 수업만, 시작 순', () => {
    expect(schedulesOn(rows, '2027-03-01').map((s) => s.scheduleId)).toEqual([2, 1]);
    // 3/8(월)에는 2번 행이 끝났다
    expect(schedulesOn(rows, '2027-03-08').map((s) => s.scheduleId)).toEqual([1]);
    expect(schedulesOn(rows, '2027-03-02')).toEqual([]);
  });

  it('반 여러 개의 오늘 수업을 시간 순으로', () => {
    const classes = [
      { classId: 1, name: 'A반', schedules: [rows[0]] },
      { classId: 2, name: 'B반', schedules: [rows[1]] },
    ] as AcademyClass[];
    expect(todaysClasses(classes, '2027-03-01').map((l) => l.academyClass.name)).toEqual(['B반', 'A반']);
  });
});

describe('timetableSummary', () => {
  it('같은 시간 요일은 묶고, 예정된 변경은 따로', () => {
    const summary = timetableSummary([
      schedule({ dayOfWeek: 1, validTo: '2027-03-07' }),
      schedule({ dayOfWeek: 3, validTo: '2027-03-07' }),
      schedule({ dayOfWeek: 5, startTime: '17:00:00', endTime: '18:00:00', validTo: '2027-03-07' }),
      schedule({ dayOfWeek: 2, validFrom: '2027-03-08' }),
    ], '2027-03-02');
    expect(summary.current).toBe('월·수 15:00–16:30, 금 17:00–18:00');
    expect(summary.upcoming).toBe('2027-03-08부터 화 15:00–16:30');
  });

  it('시간표가 없으면', () => {
    expect(timetableSummary([], '2027-03-02')).toEqual({ current: '시간표 없음', upcoming: null });
  });
});

describe('slotsError', () => {
  it('같은 요일 겹침, 종료가 시작보다 빠름', () => {
    expect(slotsError([
      { dayOfWeek: 1, startTime: '15:00', endTime: '16:30' },
      { dayOfWeek: 1, startTime: '16:00', endTime: '17:00' },
    ])).toBe('월요일 수업 시간이 겹쳐요.');
    expect(slotsError([{ dayOfWeek: 2, startTime: '16:00', endTime: '15:00' }])).toBe('종료 시각은 시작 시각보다 늦어야 해요.');
  });
  it('끝과 시작이 같거나 요일이 다르면 괜찮다', () => {
    expect(slotsError([
      { dayOfWeek: 1, startTime: '15:00', endTime: '16:00' },
      { dayOfWeek: 1, startTime: '16:00', endTime: '17:00' },
      { dayOfWeek: 2, startTime: '15:30', endTime: '16:30' },
    ])).toBeNull();
  });
});

describe('slotsFromSchedules / retentionLabel', () => {
  it('지금 유효한 시간표를 편집 칸으로', () => {
    expect(slotsFromSchedules([
      schedule({ dayOfWeek: 3 }), schedule({ dayOfWeek: 1 }), schedule({ dayOfWeek: 2, validFrom: '2027-04-01' }),
    ], '2027-03-02')).toEqual([
      { dayOfWeek: 1, startTime: '15:00', endTime: '16:30' },
      { dayOfWeek: 3, startTime: '15:00', endTime: '16:30' },
    ]);
  });
  it('보유 기간', () => {
    expect(retentionLabel(365)).toBe('1년');
    expect(retentionLabel(730)).toBe('2년');
    expect(retentionLabel(90)).toBe('90일');
  });
});
