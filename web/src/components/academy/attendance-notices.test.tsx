// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AttendanceNotice } from '@/api/attendanceNotice';
import { AttendanceNoticesPanel } from '@/components/academy/attendance-notices-panel';
import { ChildNotices } from '@/components/guardian/child-notices';
import { confirmEffect, noticeDateRange, noticeSummary } from '@/lib/attendanceNotice';
import { button, cleanup, click, dialog, render, textOf, type, waitFor } from '@/test/dom';

// 보호자 출석 연락: 보호자 보내기·취소, 학원 목록·확인·반려 (사유 칸 없음)

const api = vi.hoisted(() => ({
  getChildNotices: vi.fn(), sendNotice: vi.fn(), cancelNotice: vi.fn(), getNoticesOfDate: vi.fn(),
  getNoticesOfStudent: vi.fn(), confirmNotice: vi.fn(), rejectNotice: vi.fn(),
}));
vi.mock('@/api/attendanceNotice', () => api);

const notice = (over: Partial<AttendanceNotice> = {}): AttendanceNotice => ({
  noticeId: 1, studentId: 7, studentName: '김민준', type: 'ABSENT', date: '2027-03-09', status: 'PENDING',
  sentAt: '2027-03-02T10:00:00', closedAt: null, ...over,
});

beforeEach(() => {
  api.getChildNotices.mockResolvedValue([]);
  api.getNoticesOfDate.mockResolvedValue([]);
  api.getNoticesOfStudent.mockResolvedValue([]);
});
afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

describe('출석 연락 문구', () => {
  it('날짜 범위는 오늘~30일 뒤, 확인 효과는 결석만 사유 결석', () => {
    expect(noticeDateRange('2027-03-02')).toEqual({ min: '2027-03-02', max: '2027-04-01' });
    expect(confirmEffect('ABSENT')).toBe('그날 수업이 사유 결석으로 바뀌어요.');
    expect(confirmEffect('LATE')).toBe('출석 판정은 그대로이고 "미리 연락함"으로 남아요.');
    expect(noticeSummary({ type: 'EARLY_LEAVE', date: '2027-03-09' })).toBe('3/9 (화) 일찍 가요');
  });
});

describe('보호자: 학원에 출석 연락', () => {
  it('종류와 날짜만 보낸다 (사유 칸 없음), 날짜는 오늘~30일', async () => {
    api.sendNotice.mockResolvedValue(notice({ type: 'LATE' }));
    await render(<ChildNotices studentId={7} today="2027-03-02" canSend />);
    const form = await waitFor(() => document.querySelector<HTMLFormElement>('form[aria-label="출석 연락 보내기"]'));
    expect(form.querySelector('textarea')).toBeNull();
    expect([...form.querySelectorAll('label')].map(textOf)).toEqual(['결석해요', '늦어요', '일찍 가요', '날짜 (수업 있는 날)']);
    const date = form.querySelector<HTMLInputElement>('#notice-date')!;
    expect([date.min, date.max]).toEqual(['2027-03-02', '2027-04-01']);

    await click(form.querySelector<HTMLInputElement>('input[value="LATE"]')!);
    await type(date, '2027-03-09');
    await click(button('연락 보내기', form)!);
    await waitFor(() => api.sendNotice.mock.calls.length === 1);
    expect(api.sendNotice).toHaveBeenCalledWith(7, 'LATE', '2027-03-09');
    await waitFor(() => document.body.textContent?.includes('3/9 (화) 늦어요 연락을 보냈어요.'));
    expect(api.getChildNotices).toHaveBeenCalledTimes(2);
  });

  it('처리 전 연락만 취소 버튼 (확인 뒤 취소)', async () => {
    api.getChildNotices.mockResolvedValue([notice(), notice({ noticeId: 2, status: 'CONFIRMED', date: '2027-03-02' })]);
    api.cancelNotice.mockResolvedValue(notice({ status: 'CANCELLED' }));
    await render(<ChildNotices studentId={7} today="2027-03-02" canSend />);
    const rows = await waitFor(() => {
      const found = [...document.querySelectorAll<HTMLElement>('[data-testid="child-notice"]')];
      return found.length === 2 && found;
    });
    expect(textOf(rows[1])).toBe('3/2 (화) 결석해요확인됨');
    expect(rows[1].querySelector('button')).toBeNull();

    await click(button('취소', rows[0])!);
    expect(textOf(await waitFor(dialog))).toContain('3/9 (화) 결석해요 연락을 취소할까요?');
    await click(button('연락 취소', dialog()!)!);
    await waitFor(() => api.cancelNotice.mock.calls.length === 1);
    expect(api.cancelNotice).toHaveBeenCalledWith(7, 1);
  });

  it('퇴원한 자녀는 보내기 없이 지난 연락만', async () => {
    api.getChildNotices.mockResolvedValue([notice({ status: 'REJECTED' })]);
    await render(<ChildNotices studentId={7} today="2027-03-02" canSend={false} />);
    await waitFor(() => document.querySelector('[data-testid="child-notice"]'));
    expect(document.querySelector('form')).toBeNull();
  });

  it('서버가 막으면(수업 없는 날 등) 그 문구', async () => {
    const { ApiError } = await import('@/api/client');
    api.sendNotice.mockRejectedValue(new ApiError(404, 'E018', '그날 이 학생의 수업이 없습니다.'));
    await render(<ChildNotices studentId={7} today="2027-03-02" canSend />);
    await click(button('연락 보내기', await waitFor(() => document.querySelector('form')))!);
    await waitFor(() => document.body.textContent?.includes('그날 이 학생의 수업이 없습니다.'));
  });
});

describe('학원: 보호자 출석 연락 목록', () => {
  it('그날 목록은 학생 이름, 결석 확인 창은 사유 결석으로 바뀐다고 알리고 확인 뒤 onDecided', async () => {
    api.getNoticesOfDate.mockResolvedValue([notice(), notice({ noticeId: 2, studentName: '이서연', type: 'LATE', status: 'CONFIRMED' })]);
    api.confirmNotice.mockResolvedValue(notice({ status: 'CONFIRMED' }));
    const onDecided = vi.fn();
    await render(<AttendanceNoticesPanel storeId={1} source={{ date: '2027-03-09' }} canDecide onDecided={onDecided} />);
    const rows = await waitFor(() => {
      const found = [...document.querySelectorAll<HTMLElement>('[data-testid="attendance-notice"]')];
      return found.length === 2 && found;
    });
    expect(api.getNoticesOfDate).toHaveBeenCalledWith(1, '2027-03-09');
    expect(textOf(rows[0])).toContain('김민준결석 연락확인 전');
    expect(rows[1].querySelector('button')).toBeNull(); // 처리한 연락은 버튼 없음

    await click(rows[0].querySelector<HTMLButtonElement>('button[aria-label="김민준 3/9 (화) 결석 연락 확인"]')!);
    const d = await waitFor(dialog);
    expect(textOf(d)).toContain('김민준 · 3/9 (화) 결석해요 연락을 확인할까요?');
    expect(textOf(d)).toContain('그날 수업이 사유 결석으로 바뀌어요.');
    await click(button('확인', d)!);
    await waitFor(() => api.confirmNotice.mock.calls.length === 1);
    expect(api.confirmNotice).toHaveBeenCalledWith(1, 1);
    await waitFor(() => onDecided.mock.calls.length === 1);
  });

  it('지각 연락 확인 창은 판정이 그대로라고 알린다, 반려도 확인 뒤', async () => {
    api.getNoticesOfStudent.mockResolvedValue([notice({ type: 'LATE' })]);
    api.rejectNotice.mockResolvedValue(notice({ status: 'REJECTED' }));
    await render(<AttendanceNoticesPanel storeId={1} source={{ studentId: 7 }} canDecide />);
    const row = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="attendance-notice"]'));
    expect(api.getNoticesOfStudent).toHaveBeenCalledWith(1, 7);
    expect(textOf(row)).toContain('3/9 (화)지각 연락'); // 학생 상세는 날짜를 앞에

    await click(button('확인', row)!);
    expect(textOf(await waitFor(dialog))).toContain('출석 판정은 그대로이고 "미리 연락함"으로 남아요.');
    await click(button('닫기', dialog()!)!);
    expect(api.confirmNotice).not.toHaveBeenCalled();

    await click(button('반려', row)!);
    await click(button('반려', await waitFor(dialog))!);
    await waitFor(() => api.rejectNotice.mock.calls.length === 1);
  });

  it('강사(canDecide=false)는 목록만', async () => {
    api.getNoticesOfDate.mockResolvedValue([notice()]);
    await render(<AttendanceNoticesPanel storeId={1} source={{ date: '2027-03-09' }} canDecide={false} />);
    const row = await waitFor(() => document.querySelector<HTMLElement>('[data-testid="attendance-notice"]'));
    expect(row.querySelector('button')).toBeNull();
  });

  it('연락이 없으면 안내', async () => {
    await render(<AttendanceNoticesPanel storeId={1} source={{ date: '2027-03-09' }} canDecide />);
    await waitFor(() => document.body.textContent?.includes('받은 연락이 없어요.'));
  });
});
