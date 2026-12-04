import { describe, expect, it } from 'vitest';
import { ApiError } from '@/api/client';
import type { CorrectionRequest, CorrectionResult, WorkItem, WorkStatus } from '@/api/attendance';
import {
  addDefaults, canAddOnDate, canAddToSchedule, canEditRecord, correctionFormError, fromInputValue,
  inlineForbiddenMessage, isOwnRequest, rangeLabel, reasonLabel, requestChangeLabel, resultMessage, reviewedNotice,
  toInputValue,
} from '@/lib/correction';

const item = (status: WorkStatus, overrides: Partial<WorkItem> = {}): WorkItem => ({
  scheduleId: 1,
  attendanceId: status === 'BEFORE_WORK' || status === 'ABSENT' ? null : 10,
  memberId: 1,
  memberName: '직원',
  scheduledStartAt: '2030-01-07T09:00:00',
  scheduledEndAt: '2030-01-07T18:00:00',
  breakMinutes: 60,
  clockInAt: status === 'BEFORE_WORK' || status === 'ABSENT' ? null : '2030-01-07T09:10:00',
  clockOutAt: status === 'COMPLETED' ? '2030-01-07T18:00:00' : null,
  status,
  late: false,
  earlyLeave: false,
  unscheduled: false,
  workMinutes: null,
  originalClockInAt: null,
  originalClockOutAt: null,
  source: 'PUNCH',
  corrected: false,
  managerReviewed: false,
  pendingRequest: null,
  ...overrides,
});

const pending = {
  requestId: 5, type: 'EDIT' as const, clockInAt: '2030-01-07T09:00:00', clockOutAt: '2030-01-07T18:00:00',
  pendingReason: 'APPROVAL_MODE' as const, requestedAt: '2030-01-10T12:00:00',
};

describe('입력값', () => {
  it('datetime-local 값과 서버 시각을 오간다', () => {
    expect(toInputValue('2030-01-07T09:10:30')).toBe('2030-01-07T09:10');
    expect(toInputValue(null)).toBe('');
    expect(fromInputValue('2030-01-07T09:10')).toBe('2030-01-07T09:10:00');
  });

  it('빈 값 → 역전 → 미래 순서로 하나만 알려 준다', () => {
    const now = '2030-01-10T12:00:00';
    expect(correctionFormError('', '2030-01-07T18:00', now)).toContain('모두 입력');
    expect(correctionFormError('2030-01-07T18:00', '2030-01-07T18:00', now)).toContain('늦어야');
    expect(correctionFormError('2030-01-07T18:00', '2030-01-07T09:00', now)).toContain('늦어야');
    expect(correctionFormError('2030-01-10T11:00', '2030-01-10T12:01', now)).toContain('지나지 않은');
    expect(correctionFormError('2030-01-10T11:00', '2030-01-10T12:00', now)).toBeNull();
  });
});

describe('버튼을 보일지', () => {
  it('기록 수정: 기록이 있고 근무 중이 아니고 대기 요청이 없을 때', () => {
    expect(canEditRecord(item('COMPLETED'))).toBe(true);
    expect(canEditRecord(item('MISSING_CLOCK_OUT'))).toBe(true);
    expect(canEditRecord(item('WORKING'))).toBe(false);
    expect(canEditRecord(item('ABSENT'))).toBe(false);
    expect(canEditRecord(item('COMPLETED', { pendingRequest: pending }))).toBe(false);
  });

  it('일정에 기록 추가: 결근으로 끝난 일정만', () => {
    expect(canAddToSchedule(item('ABSENT'))).toBe(true);
    expect(canAddToSchedule(item('BEFORE_WORK'))).toBe(false);
    expect(canAddToSchedule(item('ABSENT', { pendingRequest: { ...pending, type: 'ADD' } }))).toBe(false);
  });

  it('근무가 없는 지난 날에만 일정 외 근무 추가', () => {
    expect(canAddOnDate('2030-01-09', '2030-01-10', [])).toBe(true);
    expect(canAddOnDate('2030-01-10', '2030-01-10', [])).toBe(false);
    expect(canAddOnDate('2030-01-09', '2030-01-10', [item('ABSENT')])).toBe(false);
  });

  it('추가 폼 처음 값은 일정 시각, 일정이 없으면 09:00~18:00', () => {
    expect(addDefaults('2030-01-07', item('ABSENT'))).toEqual({ clockIn: '2030-01-07T09:00', clockOut: '2030-01-07T18:00' });
    expect(addDefaults('2030-01-09')).toEqual({ clockIn: '2030-01-09T09:00', clockOut: '2030-01-09T18:00' });
  });
});

describe('안내 문구', () => {
  const result = (overrides: Partial<CorrectionResult>): CorrectionResult => ({
    result: 'PENDING', pendingReason: 'APPROVAL_MODE', item: null, request: null, ...overrides,
  });

  it('저장 결과: 반영 / 승인 요청 / 사장님이 확인한 기록', () => {
    expect(resultMessage(result({ result: 'APPLIED', pendingReason: null }))).toBe('반영했어요.');
    expect(resultMessage(result({}))).toContain('승인 요청을 보냈어요');
    expect(resultMessage(result({ pendingReason: 'MANAGER_REVIEWED' }))).toContain('사장님이 확인한 기록이라 승인이 필요해요');
  });

  it('관리자가 확인한 본인 기록은 미리 알려 준다', () => {
    expect(reviewedNotice(item('COMPLETED', { managerReviewed: true }), true)).toContain('승인이 필요해요');
    expect(reviewedNotice(item('COMPLETED', { managerReviewed: true }), false)).toBeNull();
    expect(reviewedNotice(item('COMPLETED'), true)).toBeNull();
  });

  it('사유 라벨', () => {
    expect(reasonLabel('FORGOT_CLOCK_OUT', null)).toBe('퇴근 버튼 깜빡함');
    expect(reasonLabel('OTHER', '병원')).toBe('기타 · 병원');
    expect(reasonLabel(null, '메모만')).toBe('메모만');
    expect(reasonLabel(null, null)).toBe('사유 없음');
  });

  it('시각 구간: 퇴근 없음, 날짜를 넘는 퇴근', () => {
    expect(rangeLabel('2030-01-07T09:00:00', '2030-01-07T18:00:00')).toBe('09:00 ~ 18:00');
    expect(rangeLabel('2030-01-07T09:00:00', null)).toBe('09:00 ~ (퇴근 없음)');
    expect(rangeLabel('2030-01-07T22:00:00', '2030-01-08T06:00:00')).toMatch(/^22:00 ~ .+ 06:00$/);
    expect(rangeLabel(null, null)).toBe('-');
  });

  it('요청 목록의 변경 내용', () => {
    const request = {
      type: 'EDIT', currentClockInAt: '2030-01-07T09:10:00', currentClockOutAt: '2030-01-07T18:00:00',
      requestedClockInAt: '2030-01-07T09:00:00', requestedClockOutAt: '2030-01-07T18:00:00', memberId: 3,
    } as CorrectionRequest;
    expect(requestChangeLabel(request)).toBe('09:10 ~ 18:00 → 09:00 ~ 18:00');
    expect(requestChangeLabel({ ...request, type: 'ADD' })).toBe('기록 추가 09:00 ~ 18:00');
    expect(isOwnRequest(request, 3)).toBe(true);
    expect(isOwnRequest(request, null)).toBe(false);
  });

  it('403 중 권한이 사라진 게 아닌 경우만 그 자리에서 알려 준다', () => {
    expect(inlineForbiddenMessage(new ApiError(403, 'T013', 'x'))).toContain('사장님만 승인');
    expect(inlineForbiddenMessage(new ApiError(403, 'C005', 'x'))).toContain('사장님 기록');
    expect(inlineForbiddenMessage(new ApiError(409, 'T010', 'x'))).toBeNull();
    expect(inlineForbiddenMessage(new Error('x'))).toBeNull();
  });
});
