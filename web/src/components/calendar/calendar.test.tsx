// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { CalendarHeader } from '@/components/calendar/calendar-header';
import { MonthGrid } from '@/components/calendar/month-grid';
import { HOUR_HEIGHT, WeekTimeGrid } from '@/components/calendar/week-time-grid';
import { minutesOf, type TimeBlock } from '@/lib/calendarLayout';
import { cleanup, click, render, textOf } from '@/test/dom';

afterEach(cleanup);

interface Lesson extends TimeBlock {
  name: string;
}
const lesson = (id: number, columnKey: string, start: string, end: string, name = `수업${id}`): Lesson =>
  ({ id, columnKey, name, startMin: minutesOf(start), endMin: end === '24:00' ? 1440 : minutesOf(end) });
const columns = ['1', '2', '3'].map((key) => ({ key, label: ['월', '화', '수'][Number(key) - 1], highlight: key === '2' }));
const grid = (items: Lesson[], renderSlot?: (key: string, hour: number) => React.ReactNode) => render(
  <WeekTimeGrid label="시간표" columns={columns} items={items} renderSlot={renderSlot}
    renderBlock={(l) => <button type="button">{l.name}</button>} />,
);
const blocks = () => [...document.querySelectorAll<HTMLElement>('[data-testid="time-block"]')];

describe('WeekTimeGrid', () => {
  it('시간 범위는 일정이 있는 시간대 앞뒤 1시간, 블록은 열·시작·길이대로', async () => {
    await grid([lesson(1, '2', '14:00', '15:30'), lesson(2, '3', '18:00', '20:00')]);
    const root = document.querySelector('[data-testid="week-time-grid"]')!;
    expect(root.getAttribute('data-start-hour')).toBe('13');
    expect(root.getAttribute('data-end-hour')).toBe('21');
    expect([...document.querySelectorAll('[data-testid="time-grid-hour"]')].map((h) => textOf(h)))
      .toEqual(['13:00', '14:00', '15:00', '16:00', '17:00', '18:00', '19:00', '20:00']);
    const [a, b] = blocks();
    expect(a.dataset.column).toBe('2');
    expect(a.style.top).toBe(`${HOUR_HEIGHT}px`);
    expect(a.style.height).toBe(`${HOUR_HEIGHT * 1.5}px`);
    expect(b.dataset.column).toBe('3');
    expect(b.style.top).toBe(`${HOUR_HEIGHT * 5}px`);
  });

  it('같은 열에서 겹치는 일정은 나란히 (왼쪽·너비)', async () => {
    await grid([lesson(1, '1', '09:00', '12:00'), lesson(2, '1', '10:00', '11:00')]);
    const [a, b] = blocks();
    expect([a.style.left, a.style.width]).toEqual(['0%', '50%']);
    expect([b.style.left, b.style.width]).toEqual(['50%', '50%']);
  });

  it('여러 열에 같은 시간 일정이 있어도 각 열의 단독 블록은 100% 폭, 같은 열 A·B 겹침은 50%·C는 100%', async () => {
    await grid([
      lesson(1, '1', '09:00', '12:00'), lesson(2, '1', '11:00', '14:00'), lesson(3, '1', '15:00', '17:00'),
      lesson(4, '2', '09:00', '20:00'), lesson(5, '3', '10:00', '13:00'),
    ]);
    const width = (id: number) => blocks()[[1, 2, 3, 4, 5].indexOf(id)].style.width;
    expect([width(1), width(2), width(3)]).toEqual(['50%', '50%', '100%']);
    expect(width(4)).toBe('100%');
    expect(width(5)).toBe('100%');
  });

  it('익일 종료(24시로 자른 블록)는 그날 끝까지, 범위도 24시까지', async () => {
    await grid([lesson(1, '1', '22:00', '24:00')]);
    const root = document.querySelector('[data-testid="week-time-grid"]')!;
    expect(root.getAttribute('data-end-hour')).toBe('24');
    const [a] = blocks();
    expect(a.style.top).toBe(`${HOUR_HEIGHT}px`);
    expect(a.style.height).toBe(`${HOUR_HEIGHT * 2}px`);
  });

  it('열 머리: 강조 열, 빈 칸은 renderSlot으로 (시간마다)', async () => {
    const slot = vi.fn((key: string, hour: number) => <button type="button" aria-label={`${key}-${hour}`} />);
    await grid([lesson(1, '1', '09:00', '10:00')], slot);
    const heads = [...document.querySelectorAll('[data-testid="time-grid-head"]')];
    expect(heads.map((h) => textOf(h))).toEqual(['월', '화', '수']);
    expect(heads[1].className).toContain('text-violet-600');
    // 8~11시 범위 × 3열
    expect(slot).toHaveBeenCalledTimes(9);
    expect(document.querySelector('[aria-label="3-10"]')).not.toBeNull();
  });
});

describe('MonthGrid', () => {
  const chips = (date: string) => (date === '2026-12-23'
    ? ['a', 'b', 'c', 'd', 'e'].map((t) => <span key={t} data-testid="chip">{t}</span>)
    : []);

  it('월요일 시작, 앞뒤 달 칸, 오늘 진한 원, 칩 3개 + "+N개"', async () => {
    const onSelect = vi.fn();
    await render(<MonthGrid month="2026-12" today="2026-12-23" label="12월" cellLabel={(d) => d} chips={chips} onSelect={onSelect} />);
    expect([...document.querySelectorAll('[data-testid="month-weekday"]')].map((w) => textOf(w)))
      .toEqual(['월', '화', '수', '목', '금', '토', '일']);
    const cells = [...document.querySelectorAll<HTMLButtonElement>('[data-date]')];
    // 2026-12-01은 화요일: 앞 칸은 11/30(월)
    expect(cells[0].dataset.date).toBe('2026-11-30');
    expect(cells[0].dataset.inMonth).toBe('false');
    expect(cells[0].className).toContain('bg-muted');
    expect(cells[1].dataset.inMonth).toBe('true');
    expect(textOf(document.querySelector('[data-testid="month-today"]')!)).toBe('23');
    const busy = cells.find((c) => c.dataset.date === '2026-12-23')!;
    expect(busy.querySelectorAll('[data-testid="chip"]')).toHaveLength(3);
    expect(textOf(busy.querySelector('[data-testid="month-more"]')!)).toBe('+2개');

    // 칸은 버튼: 누르면 고른다
    await click(busy);
    expect(onSelect).toHaveBeenCalledWith('2026-12-23');
  });
});

describe('CalendarHeader', () => {
  it('보기 전환은 2개 이상일 때만, 고른 보기는 aria-pressed', async () => {
    const onView = vi.fn();
    await render(<CalendarHeader title="12/21 ~ 12/27" prevLabel="이전 주" nextLabel="다음 주" todayLabel="이번 주"
      onPrev={() => {}} onNext={() => {}} onToday={() => {}}
      views={[{ key: 'staff', label: '직원별' }, { key: 'time', label: '시간대' }]} view="staff" onViewChange={onView} />);
    expect(textOf(document.querySelector('[data-testid="calendar-title"]')!)).toBe('12/21 ~ 12/27');
    expect(document.querySelector('[data-view="staff"]')!.getAttribute('aria-pressed')).toBe('true');
    await click(document.querySelector('[data-view="time"]')!);
    expect(onView).toHaveBeenCalledWith('time');

    await render(<CalendarHeader title="x" prevLabel="p" nextLabel="n" todayLabel="t" onPrev={() => {}} onNext={() => {}}
      onToday={() => {}} views={[{ key: 'staff', label: '직원별' }]} view="staff" onViewChange={onView} />);
    expect(document.querySelector('[role="group"]')).toBeNull();
  });
});
