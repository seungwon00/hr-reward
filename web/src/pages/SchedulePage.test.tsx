import { describe, expect, it } from 'vitest';
import type { Schedule } from '@/api/schedule';
import { WeekTable } from '@/pages/SchedulePage';
import { markup, textOf } from '@/test/markup';

// 2026-12-14(월) 주
const DATES = ['2026-12-14', '2026-12-15', '2026-12-16', '2026-12-17', '2026-12-18', '2026-12-19', '2026-12-20'];

const schedule = (scheduleId: number, memberId: number, startAt: string, endAt: string, swap: Schedule['swap']): Schedule => ({
  scheduleId, memberId, memberName: memberId === 1 ? '김직원' : '이직원', startAt, endAt, breakMinutes: 30, workMinutes: 210, swap,
});

const render = (schedules: Schedule[], locked = false) => markup(
  <WeekTable dates={DATES} today="2026-12-14" isLocked={() => locked}
    board={{
      rows: [{ memberId: 1, name: '김직원', active: true }, { memberId: 2, name: '이직원', active: true }],
      schedules,
      closed: [],
    }}
    editorFor={(_target, trigger) => trigger} />,
);

const chips = (html: string) => [...html.matchAll(/data-testid="swap-chip"[^>]*>(.*?)<\/span>/g)].map((m) => textOf(m[1]));

describe('근무표 대타 칩', () => {
  it('OPEN은 "대타 구함", TAKEN은 "대타 · 원래 OOO"를 칩 둘째 줄에 보여 준다', () => {
    const html = render([
      schedule(1, 1, '2026-12-15T18:00:00', '2026-12-15T22:00:00',
        { swapId: 10, status: 'OPEN', originalMemberId: 1, originalMemberName: '김직원' }),
      // 김직원 근무를 이직원이 받음 → 이직원 행에 표시
      schedule(2, 2, '2026-12-16T18:00:00', '2026-12-16T22:00:00',
        { swapId: 11, status: 'TAKEN', originalMemberId: 1, originalMemberName: '김직원' }),
      schedule(3, 1, '2026-12-17T09:00:00', '2026-12-17T13:00:00', null),
    ]);

    expect(chips(html)).toEqual(['대타 구함', '대타 · 원래 김직원']);
    expect(html).toContain('aria-label="김직원 12/15 (화) 18:00 ~ 22:00 · 휴게 30분 대타 구함 수정"');
    expect(html).toContain('aria-label="이직원 12/16 (수) 18:00 ~ 22:00 · 휴게 30분 대타 · 원래 김직원 수정"');
  });

  it('대타가 없으면 칩 둘째 줄은 휴게시간 그대로', () => {
    const html = render([schedule(3, 1, '2026-12-17T09:00:00', '2026-12-17T13:00:00', null)]);

    expect(chips(html)).toEqual([]);
    expect(textOf(html)).toContain('휴게 30분');
  });

  it('마감된 날의 칩도 읽을 때 대타 표시가 들린다', () => {
    const html = render([
      schedule(2, 2, '2026-12-16T18:00:00', '2026-12-16T22:00:00',
        { swapId: 11, status: 'TAKEN', originalMemberId: 1, originalMemberName: '김직원' }),
    ], true);

    expect(html).toContain('aria-label="이직원 12/16 (수) 18:00 ~ 22:00 · 휴게 30분 대타 · 원래 김직원 근태 마감됨"');
  });
});
