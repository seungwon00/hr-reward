import { describe, expect, it } from 'vitest';
import type { WorkItem, WorkStatus } from '@/api/attendance';
import {
  addMonths, dayResult, itemResult, itemsByDate, monthGrid, monthLabel, monthSummary, scheduledItems,
} from '@/lib/calendar';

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
  originalClockInAt: null,
  originalClockOutAt: null,
  source: null,
  corrected: false,
  managerReviewed: false,
  pendingRequest: null,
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

describe('월간 격자: 그 달에 필요한 주 수만큼', () => {
  it('5주: 2030-01 (1일 화요일, 31일)', () => {
    const grid = monthGrid('2030-01');
    expect(grid).toHaveLength(35);
    expect(grid[0]).toBe('2029-12-31');
    expect(grid[34]).toBe('2030-02-03');
  });

  it('4주: 2027-02 (1일 월요일, 28일)', () => {
    const grid = monthGrid('2027-02');
    expect(grid).toHaveLength(28);
    expect(grid[0]).toBe('2027-02-01');
    expect(grid[27]).toBe('2027-02-28');
  });

  it('6주: 2030-09 (1일 일요일, 30일)', () => {
    const grid = monthGrid('2030-09');
    expect(grid).toHaveLength(42);
    expect(grid[0]).toBe('2030-08-26');
    expect(grid[41]).toBe('2030-10-06');
  });

  it('마지막 날이 일요일이면 다음 달 줄을 만들지 않는다: 2029-09 (1일 토요일, 30일은 일요일)', () => {
    const grid = monthGrid('2029-09');
    expect(grid).toHaveLength(35);
    expect(grid[34]).toBe('2029-09-30');
  });

  it('윤년 2월', () => {
    expect(monthGrid('2028-02').at(-1)! >= '2028-02-29').toBe(true);
  });
});

describe('근무 항목 표시 (출퇴근 기록이 있으면 날짜와 무관하게 결과 색)', () => {
  it.each<[string, WorkItem, ReturnType<typeof itemResult>]>([
    // 오늘 퇴근 완료 + 지각·조퇴 (예: 12/2 기록이 보라색 칩으로 나오던 버그)
    ['오늘 퇴근 완료 + 지각·조퇴', item('COMPLETED', { late: true, earlyLeave: true }), 'warning'],
    ['오늘 퇴근 완료 정상', item('COMPLETED'), 'normal'],
    // 근무 중: 지금까지의 결과
    ['오늘 근무 중 (정시 출근)', item('WORKING'), 'normal'],
    ['오늘 근무 중 (지각)', item('WORKING', { late: true }), 'warning'],
    ['일정 외 근무 중', item('WORKING', { unscheduled: true, scheduleId: null }), 'unscheduled'],
    // 기록 없음: 종료 전이면 예정, 종료 후면 결근 (서버 상태)
    ['오늘 일정 종료 전 미출근', item('BEFORE_WORK', { attendanceId: null }), 'scheduled'],
    ['오늘 일정 종료 후 미출근', item('ABSENT', { attendanceId: null }), 'absent'],
    ['미퇴근', item('MISSING_CLOCK_OUT'), 'warning'],
  ])('%s', (_, workItem, expected) => {
    expect(itemResult(workItem)).toBe(expected);
  });
});

describe('날짜 칸 색', () => {
  it.each<[string, WorkItem[], ReturnType<typeof dayResult>]>([
    ['근무 없음', [], null],
    ['예정만 있으면 색 없음 (칩)', [item('BEFORE_WORK')], null],
    ['정상', [item('COMPLETED')], 'normal'],
    ['결근이 있으면 결근', [item('COMPLETED'), item('ABSENT')], 'absent'],
    ['지각이 일정 외보다 우선', [item('COMPLETED', { late: true }), item('COMPLETED', { unscheduled: true })], 'warning'],
    // 분할 근무: 오전 퇴근 완료 + 오후 예정 → 칸은 정상 색, 오후는 칩
    ['오전 완료 + 오후 예정', [item('COMPLETED'), item('BEFORE_WORK')], 'normal'],
  ])('%s', (_, items, expected) => {
    expect(dayResult(items)).toBe(expected);
  });

  it('칩은 예정 근무만', () => {
    const afternoon = item('BEFORE_WORK');
    expect(scheduledItems([item('COMPLETED'), afternoon, item('ABSENT')])).toEqual([afternoon]);
  });
});

describe('날짜별 묶기와 이번 달 요약', () => {
  const items = [
    item('COMPLETED', { late: true, earlyLeave: true, workMinutes: 450 }),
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
    expect(monthSummary(items, '2030-01')).toEqual({ workMinutes: 960, late: 1, earlyLeave: 1, absent: 1 });
    expect(monthSummary(items, '2030-02')).toEqual({ workMinutes: 480, late: 1, earlyLeave: 0, absent: 0 });
  });
});
