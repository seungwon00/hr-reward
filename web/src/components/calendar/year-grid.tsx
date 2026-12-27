import type { CSSProperties, ReactNode } from 'react';
import { Lock } from 'lucide-react';
import type { Holiday } from '@/api/holidays';
import { CalendarHeader, type CalendarView } from '@/components/calendar/calendar-header';
import { monthGrid, monthOf } from '@/lib/calendar';
import { monthDayLabel } from '@/lib/schedule';
import { monthsOf, workLevel, type WorkLevel } from '@/lib/yearCalendar';

const WEEKDAYS = ['월', '화', '수', '목', '금', '토', '일'];
const WEEKDAY_OF_DATE = ['일', '월', '화', '수', '목', '금', '토'];

/** 날짜 하나의 표시 (부르는 쪽이 정한다) */
export interface YearDay {
  /** 근무량 단계용 수 (예: 근무한 직원 수). 0이거나 없으면 칠하지 않는다 */
  count?: number;
  /** 수업 있는 날 점 */
  dot?: boolean;
  /** 칸 이름에 붙일 설명 (예: "2명 근무 · 13시간", "수업 3회") */
  label?: string;
}

/** ACADEMY: 학원 전체 휴원(회색 빗금 + "휴원"), CLASS: 그 수업 휴강(작은 표시 + 이름) */
export interface YearClosure {
  date: string;
  scope: 'ACADEMY' | 'CLASS';
  className?: string | null;
  reason?: string | null;
}

/** 범례 한 칸: 견본 모양과 글자 */
export interface YearLegendItem {
  kind: WorkLevel | 'dot' | 'academy-closed' | 'class-closed' | 'holiday' | 'sunday';
  label: string;
}

/**
 * 공휴일과 일요일 글자색: 공휴일은 진한 빨강 + 굵게, 일요일은 그보다 연한 빨강(보통 굵기).
 * 작은 숫자라 둘 다 배경 대비 4.5:1 이상인 색 안에서 나눈다 (red-700 / red-600, 어두운 화면은 red-300 / red-400).
 * 공휴일은 이름이 접근 이름·툴팁·달 아래 목록에 함께 있어 색만으로 전하지 않는다
 */
const HOLIDAY_TEXT = 'text-red-700 font-bold dark:text-red-300';
const SUNDAY_TEXT = 'text-red-600 dark:text-red-400';

const LEVEL_CLASS: Record<WorkLevel, string> = {
  none: '',
  low: 'bg-violet-500/20',
  high: 'bg-violet-500/50 font-semibold',
};

// 휴원: 회색 빗금 (색만이 아니라 무늬로도 구분)
const HATCH: CSSProperties = {
  backgroundImage: 'repeating-linear-gradient(135deg, rgb(148 163 184 / 0.45) 0 2px, transparent 2px 5px)',
};

const closureText = (c: YearClosure) => (c.scope === 'ACADEMY'
  ? `휴원${c.reason ? ` (${c.reason})` : ''}`
  : `${c.className ?? ''} 휴강${c.reason ? ` (${c.reason})` : ''}`.trim());

const dateText = (date: string) => {
  const d = new Date(`${date}T00:00:00Z`);
  return `${d.getUTCMonth() + 1}월 ${d.getUTCDate()}일 (${WEEKDAY_OF_DATE[d.getUTCDay()]})`;
};

/**
 * 연간 달력 (표시 전용): 1~12월 미니 달력, 월요일 시작. 데스크톱 4×3, 태블릿 3×4, 모바일 2열.
 * - 공휴일: 날짜 빨간 글씨 + title·칸 이름에 공휴일 이름, 각 월 아래 "12/25 기독탄신일" 목록
 * - 근무량: days[date].count 단계 배경(0 / 1~2 / 3+) + 작은 숫자(showCounts). 범례는 legend로
 * - 학원: dot이면 점, 휴원은 회색 빗금, 휴강은 모서리 표시. 이름·사유는 월 아래 목록과 칸 이름에 글자로
 * - 마감된 달은 월 제목 옆 자물쇠, 오늘은 테두리
 * onSelectDate가 있으면 날짜 칸이 버튼(Tab으로 옮기고 Enter로 고른다), onSelectMonth가 있으면 월 제목이 버튼
 */
export function YearGrid({
  year, today, label, holidays, days, closures = [], closedMonths = [], showCounts = true, legend,
  onSelectDate, onSelectMonth, dimmed = false,
}: {
  year: number;
  today: string;
  /** 달력 이름 (화면 읽기 프로그램) */
  label: string;
  holidays: Holiday[];
  days?: ReadonlyMap<string, YearDay>;
  closures?: YearClosure[];
  closedMonths?: number[];
  /** 칸에 count 숫자를 쓸지 (한 사람만 보면 1뿐이라 끈다) */
  showCounts?: boolean;
  legend?: YearLegendItem[];
  onSelectDate?: (date: string) => void;
  onSelectMonth?: (month: string) => void;
  /** 불러오는 중이면 흐리게 */
  dimmed?: boolean;
}) {
  const holidayByDate = new Map(holidays.map((h) => [h.date, h]));
  const closuresByDate = new Map<string, YearClosure[]>();
  for (const c of closures) closuresByDate.set(c.date, [...(closuresByDate.get(c.date) ?? []), c]);

  return (
    <div className={`flex flex-col gap-4 motion-safe:transition-opacity motion-safe:duration-200 ${dimmed ? 'opacity-50' : ''}`}>
      {legend && legend.length > 0 && <Legend items={legend} />}
      <div role="group" aria-label={label} data-testid="year-grid"
        className="grid grid-cols-2 gap-3 md:grid-cols-3 lg:grid-cols-4">
        {monthsOf(year).map((month) => {
          const m = Number(month.slice(5));
          const closed = closedMonths.includes(m);
          const monthHolidays = holidays.filter((h) => monthOf(h.date) === month);
          const monthClosures = closures.filter((c) => monthOf(c.date) === month);
          const title = (
            <>
              {m}월
              {closed && <Lock data-testid="year-month-lock" aria-label="근태 마감" role="img" className="h-3 w-3 text-muted-foreground" />}
            </>
          );
          return (
            <section key={month} data-testid="year-month" data-month={month} aria-label={`${year}년 ${m}월${closed ? ' 근태 마감' : ''}`}
              className="flex flex-col gap-1.5 rounded-2xl border border-border p-2">
              <h3 className="text-sm font-semibold">
                {onSelectMonth
                  ? (
                    <button type="button" data-testid="year-month-title" onClick={() => onSelectMonth(month)}
                      aria-label={`${m}월 근무표 보기${closed ? ' (근태 마감)' : ''}`}
                      className="flex items-center gap-1 rounded-md px-1 hover:bg-foreground/5">
                      {title}
                    </button>
                  )
                  : <span data-testid="year-month-title" className="flex items-center gap-1 px-1">{title}</span>}
              </h3>
              <div aria-hidden className="grid grid-cols-7 text-center text-[0.6rem] text-muted-foreground">
                {WEEKDAYS.map((w, i) => <span key={w} className={i === 6 ? SUNDAY_TEXT : ''}>{w}</span>)}
              </div>
              <div className="grid grid-cols-7 gap-px">
                {monthGrid(month).map((date) => {
                  if (monthOf(date) !== month) return <span key={date} aria-hidden className="aspect-square" />;
                  const holiday = holidayByDate.get(date);
                  const day = days?.get(date);
                  const level = workLevel(day?.count ?? 0);
                  const dayClosures = closuresByDate.get(date) ?? [];
                  const academyClosed = dayClosures.some((c) => c.scope === 'ACADEMY');
                  const classClosed = dayClosures.some((c) => c.scope === 'CLASS');
                  const isToday = date === today;
                  const isSunday = new Date(`${date}T00:00:00Z`).getUTCDay() === 0;
                  const name = [
                    dateText(date), holiday?.name, day?.label, ...dayClosures.map(closureText), isToday ? '오늘' : undefined,
                  ].filter(Boolean).join(' · ');
                  const tip = [holiday?.name, ...dayClosures.map(closureText)].filter(Boolean).join(' · ') || undefined;
                  const className = `relative flex aspect-square flex-col items-center justify-center rounded-md text-[0.7rem] leading-none tabular-nums motion-safe:transition-colors motion-safe:duration-150 ${
                    LEVEL_CLASS[level]} ${academyClosed ? 'bg-muted text-muted-foreground' : ''} ${
                    holiday ? HOLIDAY_TEXT : isSunday ? SUNDAY_TEXT : ''} ${
                    isToday ? 'ring-2 ring-inset ring-foreground' : ''}`;
                  const content = (
                    <>
                      <span>{Number(date.slice(8))}</span>
                      {showCounts && (day?.count ?? 0) > 0 && (
                        <span data-testid="year-day-count" className="text-[0.5rem] leading-none text-foreground/80">{day!.count}</span>
                      )}
                      {day?.dot && <span data-testid="year-day-dot" className="mt-0.5 h-1 w-1 rounded-full bg-violet-500" />}
                      {classClosed && <span data-testid="year-day-class-closed" className="absolute right-0.5 top-0.5 h-1.5 w-1.5 rotate-45 bg-amber-500" />}
                    </>
                  );
                  const common = {
                    'data-testid': 'year-day',
                    'data-date': date,
                    'data-level': level,
                    'data-holiday': holiday ? 'true' : undefined,
                    'data-closure': academyClosed ? 'academy' : classClosed ? 'class' : undefined,
                    'aria-label': name,
                    title: tip,
                    style: academyClosed ? HATCH : undefined,
                    className,
                  };
                  return onSelectDate
                    ? (
                      <button key={date} type="button" {...common} onClick={() => onSelectDate(date)}
                        className={`${className} hover:outline hover:outline-1 hover:outline-foreground/30 focus-visible:outline-2 focus-visible:outline-violet-500`}>
                        {content}
                      </button>
                    )
                    : <span key={date} role="img" {...common}>{content}</span>;
                })}
              </div>
              {(monthHolidays.length > 0 || monthClosures.length > 0) && (
                <ul data-testid="year-month-notes" className="flex flex-col gap-0.5 px-1 text-[0.65rem] leading-snug">
                  {monthHolidays.map((h) => (
                    <li key={h.date} data-testid="year-holiday-note" className={HOLIDAY_TEXT}>{monthDayLabel(h.date)} {h.name}</li>
                  ))}
                  {monthClosures.map((c) => (
                    <li key={`${c.date}-${c.scope}-${c.className ?? ''}`} data-testid="year-closure-note" className="text-muted-foreground">
                      {monthDayLabel(c.date)} {closureText(c)}
                    </li>
                  ))}
                </ul>
              )}
            </section>
          );
        })}
      </div>
    </div>
  );
}

/** 범례: 견본 + 글자 (색만으로 전하지 않는다) */
function Legend({ items }: { items: YearLegendItem[] }) {
  return (
    <ul data-testid="year-legend" aria-label="범례" className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
      {items.map((item) => (
        <li key={`${item.kind}-${item.label}`} data-kind={item.kind} className="flex items-center gap-1.5">
          <Swatch kind={item.kind} />
          {item.label}
        </li>
      ))}
    </ul>
  );
}

function Swatch({ kind }: { kind: YearLegendItem['kind'] }) {
  const box = 'inline-flex h-3.5 w-3.5 items-center justify-center rounded border border-border';
  switch (kind) {
    case 'dot':
      return <span aria-hidden className={box}><span className="h-1 w-1 rounded-full bg-violet-500" /></span>;
    case 'academy-closed':
      return <span aria-hidden className={`${box} bg-muted`} style={HATCH} />;
    case 'class-closed':
      return <span aria-hidden className={box}><span className="h-1.5 w-1.5 rotate-45 bg-amber-500" /></span>;
    case 'holiday':
      return <span aria-hidden className={`${box} text-[0.55rem] ${HOLIDAY_TEXT}`}>1</span>;
    case 'sunday':
      return <span aria-hidden className={`${box} text-[0.55rem] ${SUNDAY_TEXT}`}>1</span>;
    default:
      return <span aria-hidden className={`${box} ${LEVEL_CLASS[kind]}`} />;
  }
}

/**
 * 연간 달력 머리: 가운데 [◀] 2026년 [▶] + "올해". ◀는 bounds.min(매장을 만든 해), ▶는 bounds.max(공휴일 데이터 마지막 해)에서 막힌다
 */
export function YearHeader<K extends string>({
  year, bounds, thisYear, onYearChange, views, view, onViewChange, viewsLabel, actions, testId = 'year-header',
}: {
  year: number;
  bounds: { min: number; max: number };
  thisYear: number;
  onYearChange: (year: number) => void;
  views?: readonly CalendarView<K>[];
  view?: K;
  onViewChange?: (key: K) => void;
  viewsLabel?: string;
  actions?: ReactNode;
  testId?: string;
}) {
  return (
    <CalendarHeader testId={testId} title={<span data-testid="year-title">{year}년</span>}
      prevLabel="이전 해" nextLabel="다음 해" todayLabel="올해"
      prevDisabled={year <= bounds.min} nextDisabled={year >= bounds.max}
      onPrev={() => onYearChange(Math.max(bounds.min, year - 1))}
      onNext={() => onYearChange(Math.min(bounds.max, year + 1))}
      onToday={() => onYearChange(thisYear)} showToday={year !== thisYear}
      views={views} view={view} onViewChange={onViewChange} viewsLabel={viewsLabel} actions={actions} />
  );
}
