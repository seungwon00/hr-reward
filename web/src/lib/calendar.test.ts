import { describe, expect, it } from 'vitest';
import type { WorkItem, WorkStatus } from '@/api/attendance';
import { addMonths, dayResult, itemsByDate, monthGrid, monthLabel, monthSummary } from '@/lib/calendar';

let seq = 0;
const item = (status: WorkStatus, overrides: Partial<WorkItem> = {}): WorkItem => ({
  scheduleId: ++seq,
  attendanceId: seq,
  memberId: 1,
  memberName: '직원',
  scheduledStartAt: '2030-01-07T09:00:00',
  scheduledEndAt: '2030-01-07T18:00:00',
  breakMinutes: 60,
  clockInAt: null,
  clockOutAt: null,
  status,
  late: false,
  earlyLeave: false,
  unscheduled: false,
  workMinutes: status === 'COMPLETED' ? 480 : null,
  ...overrides,
});

describe('월 이동', () => {
  it.each([
    ['2030-01', 1, '2030-02'],
    ['2030-01', -1, '2029-12'],
    ['2029-12', 1, '2030-01'],
    ['2030-03', -14, '2029-01'],
  ])('%s %s개월 → %s', (month, n, expected) => {
    expect(addMonths(month, n)).toBe(expected);
  });

  it('표시 문구', () => {
    expect(monthLabel('2030-01')).toBe('2030년 1월');
  });
});

describe('월간 격자', () => {
  it('1일이 속한 주의 월요일부터 6주(42일)', () => {
    // 2030-01-01은 화요일 → 2029-12-31(월)부터
    const grid = monthGrid('2030-01');
    expect(grid).toHaveLength(42);
    expect(grid[0]).toBe('2029-12-31');
    expect(grid[41]).toBe('2030-02-10');
  });

  it('1일이 월요일이면 그날부터, 1일이 일요일이면 앞 주 월요일부터', () => {
    expect(monthGrid('2029-10')[0]).toBe('2029-10-01'); // 월요일
    expect(monthGrid('2029-09')[0]).toBe('2029-08-27'); // 9/1 토요일
    expect(monthGrid('2030-09')[0]).toBe('2030-08-26'); // 9/1 일요일
  });
});

describe('지난 날 근태 결과', () => {
  it.each<[string, WorkItem[], ReturnType<typeof dayResult>]>([
    ['근무 없음', [], null],
    ['정상', [item('COMPLETED')], 'normal'],
    ['지각', [item('COMPLETED', { late: true })], 'warning'],
    ['조퇴', [item('COMPLETED', { earlyLeave: true })], 'warning'],
    ['미퇴근', [item('MISSING_CLOCK_OUT')], 'warning'],
    ['결근', [item('ABSENT')], 'absent'],
    ['일정 외 근무', [item('COMPLETED', { unscheduled: true, scheduleId: null })], 'unscheduled'],
    ['결근이 있으면 결근', [item('COMPLETED'), item('ABSENT')], 'absent'],
    ['지각이 일정 외보다 우선', [item('COMPLETED', { late: true }), item('COMPLETED', { unscheduled: true })], 'warning'],
    ['아직 근무 중', [item('WORKING')], null],
  ])('%s', (_, items, expected) => {
    expect(dayResult(items)).toBe(expected);
  });
});

describe('날짜별 묶기와 이번 달 요약', () => {
  const items = [
    item('COMPLETED', { late: true, workMinutes: 450 }),
    item('ABSENT', { scheduledStartAt: '2030-01-08T09:00:00', scheduledEndAt: '2030-01-08T18:00:00' }),
    // 야간 근무: 시작한 날(1/31)에 속한다
    item('COMPLETED', { scheduledStartAt: '2030-01-31T22:00:00', scheduledEndAt: '2030-02-01T06:00:00', workMinutes: 450 }),
    // 다음 달 (격자에는 보이지만 요약에서는 제외)
    item('COMPLETED', { scheduledStartAt: '2030-02-01T09:00:00', scheduledEndAt: '2030-02-01T18:00:00', late: true }),
    // 일정 외 근무는 출근한 날
    item('COMPLETED', {
      scheduleId: null, scheduledStartAt: null, scheduledEndAt: null, unscheduled: true,
      clockInAt: '2030-01-10T13:00:00', workMinutes: 60,
    }),
  ];

  it('날짜별로 묶는다', () => {
    const byDate = itemsByDate(items);
    expect(byDate.get('2030-01-07')).toHaveLength(1);
    expect(byDate.get('2030-01-31')).toHaveLength(1);
    expect(byDate.get('2030-02-01')).toHaveLength(1);
    expect(byDate.get('2030-01-10')).toHaveLength(1);
  });

  it('이번 달 날짜만 요약한다', () => {
    expect(monthSummary(items, '2030-01')).toEqual({ workMinutes: 960, late: 1, absent: 1 });
    expect(monthSummary(items, '2030-02')).toEqual({ workMinutes: 480, late: 1, absent: 0 });
  });
});
