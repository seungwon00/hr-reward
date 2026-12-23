import { describe, expect, it } from 'vitest';
import type { WorkItem, WorkStatus } from '@/api/attendance';
import {
  clockInButton, clockTime, groupByStatus, isPastStart, itemDate, missedClockOuts, seoulNow, todayCard, todayItems,
  todayListItems, todaySummary, willLinkSchedule,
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
    ], '2030-01-07T10:00:00');
    expect(groups.WORKING).toHaveLength(2);
    expect(groups.BEFORE_WORK).toHaveLength(1);
    expect(groups.SCHEDULED).toHaveLength(0);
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

describe('미출근·예정 (출퇴근 화면 오늘 탭과 매장 "오늘" 요약이 같은 함수)', () => {
  const now = '2030-01-07T09:30:00';

  it('시작 시각이 지났는데 출근 기록이 없으면 미출근, 시작 전이면 예정', () => {
    const groups = groupByStatus([
      item('BEFORE_WORK'),
      item('BEFORE_WORK', { scheduledStartAt: '2030-01-07T13:00:00', scheduledEndAt: '2030-01-07T18:00:00' }),
    ], now);
    expect(groups.BEFORE_WORK).toHaveLength(1);
    expect(groups.SCHEDULED).toHaveLength(1);
    expect(groups.SCHEDULED[0].scheduledStartAt).toBe('2030-01-07T13:00:00');
  });

  it('시작 시각 정각은 아직 예정', () => {
    expect(groupByStatus([item('BEFORE_WORK')], '2030-01-07T09:00:00').SCHEDULED).toHaveLength(1);
  });

  it('요약: 출근 = 근무 중·미퇴근·퇴근 완료, 지각은 late, 미출근은 시작 지난 출근 전만 (결근·예정은 세지 않음)', () => {
    const items = [
      item('WORKING', { late: true }), item('MISSING_CLOCK_OUT'), item('COMPLETED', { late: true }),
      item('BEFORE_WORK'),
      item('BEFORE_WORK', { scheduledStartAt: '2030-01-07T13:00:00', scheduledEndAt: '2030-01-07T18:00:00' }),
      item('ABSENT'),
    ];
    expect(todaySummary(items, now)).toEqual({ clockedIn: 3, late: 2, noShow: 1 });
    // 출퇴근 화면 미출근 묶음과 같은 숫자
    expect(todaySummary(items, now).noShow).toBe(groupByStatus(items, now).BEFORE_WORK.length);
  });

  it('일정 외 근무는 출근일로 오늘에 들어간다', () => {
    const unscheduled = item('WORKING', {
      scheduleId: null, unscheduled: true, scheduledStartAt: null, scheduledEndAt: null, clockInAt: '2030-01-07T08:00:00',
    });
    expect(todayItems([unscheduled], now)).toHaveLength(1);
    expect(todaySummary([unscheduled], now).clockedIn).toBe(1);
  });
});

describe('오늘 = Asia/Seoul 날짜 (자정 경계)', () => {
  const yesterdayNight = item('BEFORE_WORK', { scheduledStartAt: '2030-01-07T22:00:00', scheduledEndAt: '2030-01-08T02:00:00' });
  const tomorrowMorning = item('BEFORE_WORK', { scheduledStartAt: '2030-01-08T00:00:00', scheduledEndAt: '2030-01-08T06:00:00' });

  it('23:59:59까지는 그날 근무, 00:00:00부터는 다음 날 근무', () => {
    const items = [yesterdayNight, tomorrowMorning];
    expect(todayItems(items, '2030-01-07T23:59:59')).toEqual([yesterdayNight]);
    expect(todayItems(items, '2030-01-08T00:00:00')).toEqual([tomorrowMorning]);
  });

  it('자정을 넘겨 화면을 열어 둬도 어제 근무는 오늘 숫자에 섞이지 않는다', () => {
    expect(todaySummary([yesterdayNight], '2030-01-07T23:59:59').noShow).toBe(1);
    expect(todaySummary([yesterdayNight], '2030-01-08T00:00:01')).toEqual({ clockedIn: 0, late: 0, noShow: 0 });
  });

  it('UTC 15:00은 서울 다음 날 0시: 브라우저 시간대와 관계없이 서울 날짜로 고른다', () => {
    const now = seoulNow(new Date('2030-01-07T15:00:00Z'));
    expect(now).toBe('2030-01-08T00:00:00');
    expect(todayItems([yesterdayNight, tomorrowMorning], now)).toEqual([tomorrowMorning]);
    // 0시 정각 시작은 아직 예정
    expect(todaySummary([tomorrowMorning], now).noShow).toBe(0);
  });
});
