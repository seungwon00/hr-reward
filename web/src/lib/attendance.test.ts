import { describe, expect, it } from 'vitest';
import type { WorkItem, WorkStatus } from '@/api/attendance';
import {
  clockInButton, clockTime, groupByStatus, isPastStart, itemDate, missedClockOuts, seoulNow, todayCard, todayListItems,
  willLinkSchedule,
} from '@/lib/attendance';

let seq = 0;
const item = (status: WorkStatus, overrides: Partial<WorkItem> = {}): WorkItem => ({
  scheduleId: ++seq,
  attendanceId: status === 'BEFORE_WORK' || status === 'ABSENT' ? null : seq,
  memberId: 1,
  memberName: '직원',
  scheduledStartAt: '2030-01-07T09:00:00',
  scheduledEndAt: '2030-01-07T18:00:00',
  breakMinutes: 60,
  clockInAt: status === 'BEFORE_WORK' || status === 'ABSENT' ? null : '2030-01-07T08:55:00',
  clockOutAt: status === 'COMPLETED' ? '2030-01-07T18:00:00' : null,
  status,
  late: false,
  earlyLeave: false,
  unscheduled: false,
  workMinutes: status === 'COMPLETED' ? 485 : null,
  originalClockInAt: null,
  originalClockOutAt: null,
  source: null,
  corrected: false,
  managerReviewed: false,
  pendingRequest: null,
  ...overrides,
});

describe('시각', () => {
  it('서울 기준 현재 시각', () => {
    expect(seoulNow(new Date('2030-01-07T00:30:15Z'))).toBe('2030-01-07T09:30:15');
    expect(seoulNow(new Date('2030-01-06T15:00:00Z'))).toBe('2030-01-07T00:00:00');
  });

  it('HH:mm과 근무 날짜', () => {
    expect(clockTime('2030-01-07T08:55:30')).toBe('08:55');
    expect(itemDate(item('WORKING'))).toBe('2030-01-07');
    expect(itemDate(item('WORKING', {
      scheduledStartAt: null, scheduledEndAt: null, unscheduled: true, clockInAt: '2030-01-08T01:00:00',
    }))).toBe('2030-01-08');
  });
});

describe('오늘 카드', () => {
  it('근무 중이면 working', () => {
    const working = item('WORKING');
    expect(todayCard([item('COMPLETED'), working, item('BEFORE_WORK')])).toEqual({ kind: 'working', item: working });
  });

  it('남은 일정이 있으면 가장 이른 일정으로 before', () => {
    const next = item('BEFORE_WORK', { scheduledStartAt: '2030-01-07T14:00:00' });
    expect(todayCard([item('COMPLETED'), next])).toEqual({ kind: 'before', next });
  });

  it('모두 퇴근했으면 마지막 퇴근으로 done', () => {
    const last = item('COMPLETED', { clockOutAt: '2030-01-07T20:00:00' });
    expect(todayCard([item('COMPLETED'), last])).toEqual({ kind: 'done', last });
  });

  it('일정도 기록도 없거나 결근만 있으면 일정 없는 before', () => {
    expect(todayCard([])).toEqual({ kind: 'before', next: null });
    expect(todayCard([item('ABSENT')])).toEqual({ kind: 'before', next: null });
  });

  it('출근 버튼: 남은 일정이 있으면 출근하기, 없거나 퇴근을 마쳤으면 일정 외 근무 시작', () => {
    expect(clockInButton(todayCard([item('WORKING')]))).toBeNull();
    expect(clockInButton(todayCard([item('BEFORE_WORK')]))).toBe('primary');
    // 분할 근무: 오전 퇴근 후 오후 일정이 남아 있으면 그대로 출근하기
    expect(clockInButton(todayCard([item('COMPLETED'), item('BEFORE_WORK')]))).toBe('primary');
    expect(clockInButton(todayCard([item('COMPLETED')]))).toBe('unscheduled');
    expect(clockInButton(todayCard([]))).toBe('unscheduled');
    expect(clockInButton(todayCard([item('ABSENT')]))).toBe('unscheduled');
  });

  it('미퇴근 기록을 골라낸다', () => {
    const missing = item('MISSING_CLOCK_OUT');
    expect(missedClockOuts([item('BEFORE_WORK'), missing])).toEqual([missing]);
  });

  it('아래 목록은 오늘 근무가 둘 이상일 때만 (미퇴근 제외)', () => {
    const morning = item('COMPLETED');
    const afternoon = item('BEFORE_WORK');
    expect(todayListItems([])).toEqual([]);
    expect(todayListItems([morning])).toEqual([]);
    // 미퇴근 안내 + 오늘 근무 1건 → 목록 숨김
    expect(todayListItems([item('MISSING_CLOCK_OUT'), afternoon])).toEqual([]);
    expect(todayListItems([morning, afternoon])).toEqual([morning, afternoon]);
    expect(todayListItems([item('MISSING_CLOCK_OUT'), morning, afternoon])).toEqual([morning, afternoon]);
  });
});

describe('일정 연결 여부 (시작 60분 전 ~ 종료 전)', () => {
  const items = [item('BEFORE_WORK')];

  it.each([
    ['2030-01-07T07:59:59', false],
    ['2030-01-07T08:00:00', true],
    ['2030-01-07T17:59:59', true],
    ['2030-01-07T18:00:00', false],
  ])('%s → %s', (now, linked) => {
    expect(willLinkSchedule(items, now)).toBe(linked);
  });

  it('이미 출근했거나 결근 처리된 일정에는 연결되지 않는다', () => {
    expect(willLinkSchedule([item('COMPLETED'), item('ABSENT')], '2030-01-07T09:00:00')).toBe(false);
    expect(willLinkSchedule([], '2030-01-07T09:00:00')).toBe(false);
  });
});

describe('관리자 오늘 현황', () => {
  it('상태별로 묶는다', () => {
    const groups = groupByStatus([
      item('WORKING'), item('BEFORE_WORK'), item('ABSENT'), item('COMPLETED'), item('WORKING'),
      item('MISSING_CLOCK_OUT'),
    ]);
    expect(groups.WORKING).toHaveLength(2);
    expect(groups.BEFORE_WORK).toHaveLength(1);
    expect(groups.ABSENT).toHaveLength(1);
    expect(groups.COMPLETED).toHaveLength(1);
    expect(groups.MISSING_CLOCK_OUT).toHaveLength(1);
  });

  it('시작 시각이 지난 미출근', () => {
    expect(isPastStart(item('BEFORE_WORK'), '2030-01-07T08:59:59')).toBe(false);
    expect(isPastStart(item('BEFORE_WORK'), '2030-01-07T09:00:01')).toBe(true);
    expect(isPastStart(item('WORKING'), '2030-01-07T10:00:00')).toBe(false);
  });
});
