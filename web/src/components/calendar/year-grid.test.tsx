// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { YearGrid, YearHeader, type YearDay } from '@/components/calendar/year-grid';
import { cleanup, click, render, textOf } from '@/test/dom';

afterEach(cleanup);

const HOLIDAYS = [
  { date: '2026-03-01', name: '3·1절', substitute: false },
  { date: '2026-03-02', name: '대체공휴일(3·1절)', substitute: true },
  { date: '2026-12-25', name: '기독탄신일', substitute: false },
];
const DAYS = new Map<string, YearDay>([
  ['2026-03-02', { count: 1, label: '1명 근무 · 8시간' }],
  ['2026-03-03', { count: 2, label: '2명 근무 · 13시간' }],
  ['2026-03-04', { count: 4, label: '4명 근무 · 30시간' }],
]);

const day = (date: string) => document.querySelector<HTMLElement>(`[data-testid="year-day"][data-date="${date}"]`)!;
const month = (m: string) => document.querySelector<HTMLElement>(`[data-testid="year-month"][data-month="${m}"]`)!;

describe('YearGrid', () => {
  it('1~12월 미니 달력을 데스크톱 4열·태블릿 3열·모바일 2열로, 월요일부터', async () => {
    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={[]} />);
    const grid = document.querySelector('[data-testid="year-grid"]')!;
    expect(grid.className).toContain('grid-cols-2');
    expect(grid.className).toContain('md:grid-cols-3');
    expect(grid.className).toContain('lg:grid-cols-4');
    expect([...document.querySelectorAll('[data-testid="year-month"]')].map((m) => m.getAttribute('data-month')))
      .toEqual(['01', '02', '03', '04', '05', '06', '07', '08', '09', '10', '11', '12'].map((m) => `2026-${m}`));
    // 2026-01-01은 목요일: 월·화·수 세 칸을 비우고 시작
    const cells = month('2026-01').querySelectorAll('.grid-cols-7')[1].children;
    expect([...cells].slice(0, 4).map((c) => c.getAttribute('data-date'))).toEqual([null, null, null, '2026-01-01']);
    expect(month('2026-01').querySelectorAll('[data-testid="year-day"]')).toHaveLength(31);
    expect(day('2026-12-24').getAttribute('aria-label')).toContain('오늘');
    expect(day('2026-12-24').className).toContain('ring-2');
  });

  it('공휴일은 진한 빨강·굵게 + title·칸 이름에 이름, 월 아래에 "12/25 기독탄신일"', async () => {
    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={HOLIDAYS} />);
    const christmas = day('2026-12-25');
    expect(christmas.className).toContain('text-red-700');
    expect(christmas.className).toContain('font-bold');
    expect(christmas.getAttribute('title')).toBe('기독탄신일');
    expect(christmas.getAttribute('aria-label')).toBe('12월 25일 (금) · 기독탄신일');
    expect(day('2026-03-02').getAttribute('aria-label')).toContain('대체공휴일(3·1절)');
    expect([...month('2026-12').querySelectorAll('[data-testid="year-holiday-note"]')].map(textOf)).toEqual(['12/25 기독탄신일']);
    expect([...month('2026-03').querySelectorAll('[data-testid="year-holiday-note"]')].map(textOf))
      .toEqual(['3/1 3·1절', '3/2 대체공휴일(3·1절)']);
    expect(month('2026-04').querySelector('[data-testid="year-month-notes"]')).toBeNull();
  });

  it('일요일은 공휴일보다 연한 빨강(보통 굵기). 일요일인 공휴일은 공휴일 모양', async () => {
    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={HOLIDAYS}
      legend={[{ kind: 'holiday', label: '공휴일' }, { kind: 'sunday', label: '일요일' }]} />);
    const sunday = day('2026-12-27');
    expect(sunday.className).toContain('text-red-600');
    expect(sunday.className).not.toContain('text-red-700');
    expect(sunday.className).not.toContain('font-bold');
    // 2026-03-01(3·1절)은 일요일
    expect(day('2026-03-01').className).toContain('text-red-700');
    expect(day('2026-03-01').className).not.toContain('text-red-600');
    // 평일은 빨강 없음
    expect(day('2026-12-23').className).not.toMatch(/text-red-/);

    const legend = document.querySelector('[data-testid="year-legend"]')!;
    const swatch = (kind: string) => legend.querySelector(`li[data-kind="${kind}"] span`)!.className;
    expect([...legend.querySelectorAll('li')].map(textOf)).toEqual(['1공휴일', '1일요일']);
    expect(swatch('holiday')).toContain('text-red-700');
    expect(swatch('holiday')).toContain('font-bold');
    expect(swatch('sunday')).toContain('text-red-600');
    expect(swatch('sunday')).not.toContain('font-bold');
  });

  it('근무량은 0 / 1~2 / 3+ 단계 배경 + 작은 숫자, 범례는 견본과 글자', async () => {
    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={[]} days={DAYS}
      legend={[{ kind: 'none', label: '근무 없음' }, { kind: 'low', label: '1~2명' }, { kind: 'high', label: '3명 이상' }]} />);
    expect(['2026-03-01', '2026-03-02', '2026-03-03', '2026-03-04'].map((d) => day(d).dataset.level))
      .toEqual(['none', 'low', 'low', 'high']);
    expect(textOf(day('2026-03-04').querySelector('[data-testid="year-day-count"]')!)).toBe('4');
    expect(day('2026-03-01').querySelector('[data-testid="year-day-count"]')).toBeNull();
    expect(day('2026-03-03').getAttribute('aria-label')).toBe('3월 3일 (화) · 2명 근무 · 13시간');
    const legend = document.querySelector('[data-testid="year-legend"]')!;
    expect([...legend.querySelectorAll('li')].map((li) => [li.dataset.kind, textOf(li)]))
      .toEqual([['none', '근무 없음'], ['low', '1~2명'], ['high', '3명 이상']]);
  });

  it('한 사람만 볼 때(showCounts=false)는 숫자 없이 칠하기만', async () => {
    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={[]} days={DAYS} showCounts={false} />);
    expect(day('2026-03-04').dataset.level).toBe('high');
    expect(document.querySelector('[data-testid="year-day-count"]')).toBeNull();
  });

  it('학원: 수업 있는 날 점, 휴원은 빗금 + "휴원", 휴강은 작은 표시 + 수업 이름', async () => {
    await render(<YearGrid year={2027} today="2026-12-24" label="연간" holidays={[]}
      days={new Map([['2027-03-08', { dot: true, label: '수업 2회' }]])}
      closures={[
        { date: '2027-03-03', scope: 'CLASS', className: 'A반', reason: '강사 연수' },
        { date: '2027-03-10', scope: 'ACADEMY', reason: '개원기념일' },
      ]} />);
    expect(day('2027-03-08').querySelector('[data-testid="year-day-dot"]')).not.toBeNull();
    expect(day('2027-03-08').getAttribute('aria-label')).toContain('수업 2회');
    const closed = day('2027-03-10');
    expect(closed.dataset.closure).toBe('academy');
    expect(closed.style.backgroundImage).toContain('repeating-linear-gradient');
    expect(closed.getAttribute('aria-label')).toContain('휴원 (개원기념일)');
    const classClosed = day('2027-03-03');
    expect(classClosed.dataset.closure).toBe('class');
    expect(classClosed.querySelector('[data-testid="year-day-class-closed"]')).not.toBeNull();
    expect(classClosed.getAttribute('title')).toBe('A반 휴강 (강사 연수)');
    expect([...month('2027-03').querySelectorAll('[data-testid="year-closure-note"]')].map(textOf))
      .toEqual(['3/3 A반 휴강 (강사 연수)', '3/10 휴원 (개원기념일)']);
  });

  it('마감된 달은 월 제목 옆 자물쇠', async () => {
    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={[]} closedMonths={[1, 2]} />);
    expect(month('2026-01').querySelector('[data-testid="year-month-lock"]')).not.toBeNull();
    expect(month('2026-02').getAttribute('aria-label')).toBe('2026년 2월 근태 마감');
    expect(month('2026-03').querySelector('[data-testid="year-month-lock"]')).toBeNull();
  });

  it('onSelectDate·onSelectMonth가 있으면 날짜 칸·월 제목이 버튼 (Tab·Enter), 없으면 버튼이 아니다', async () => {
    const onSelectDate = vi.fn();
    const onSelectMonth = vi.fn();
    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={[]}
      onSelectDate={onSelectDate} onSelectMonth={onSelectMonth} />);
    expect(day('2026-05-05').tagName).toBe('BUTTON');
    await click(day('2026-05-05'));
    expect(onSelectDate).toHaveBeenCalledWith('2026-05-05');
    await click(month('2026-07').querySelector('[data-testid="year-month-title"]')!);
    expect(onSelectMonth).toHaveBeenCalledWith('2026-07');

    await render(<YearGrid year={2026} today="2026-12-24" label="연간" holidays={[]} />);
    expect(day('2026-05-05').tagName).toBe('SPAN');
    expect(document.querySelectorAll('[data-testid="year-grid"] button')).toHaveLength(0);
  });
});

describe('YearHeader', () => {
  const header = (year: number, onYearChange = vi.fn()) =>
    render(<YearHeader year={year} bounds={{ min: 2025, max: 2027 }} thisYear={2026} onYearChange={onYearChange} />);
  const prev = () => document.querySelector<HTMLButtonElement>('[aria-label="이전 해"]')!;
  const next = () => document.querySelector<HTMLButtonElement>('[aria-label="다음 해"]')!;

  it('◀ 2026년 ▶, 범위 끝에서는 버튼을 막는다', async () => {
    const onYearChange = vi.fn();
    await header(2026, onYearChange);
    expect(textOf(document.querySelector('[data-testid="year-title"]')!)).toBe('2026년');
    expect(document.querySelector('[data-testid="calendar-today"]')).toBeNull();
    await click(next());
    expect(onYearChange).toHaveBeenLastCalledWith(2027);
    await click(prev());
    expect(onYearChange).toHaveBeenLastCalledWith(2025);

    await header(2027);
    expect(next().disabled).toBe(true);
    expect(prev().disabled).toBe(false);
    await header(2025);
    expect(prev().disabled).toBe(true);
  });

  it('다른 해를 보면 "올해" 버튼으로 돌아온다', async () => {
    const onYearChange = vi.fn();
    await header(2027, onYearChange);
    const today = document.querySelector<HTMLButtonElement>('[data-testid="calendar-today"]')!;
    expect(textOf(today)).toBe('올해');
    await click(today);
    expect(onYearChange).toHaveBeenCalledWith(2026);
  });
});
