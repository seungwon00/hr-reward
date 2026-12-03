import { useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight, Lock } from 'lucide-react';
import { getMyRecords, type WorkItem } from '@/api/attendance';
import { getClosedPeriodsBetween, type ClosedPeriod } from '@/api/closing';
import type { ErrorView } from '@/api/errorMessage';
import { FlagBadges, StatusBadge } from '@/components/attendance/work-badges';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { ViewSizeToggle } from '@/components/ui/view-size-toggle';
import { clockTime } from '@/lib/attendance';
import {
  addMonths, dayResult, itemsByDate, monthGrid, monthLabel, monthOf, monthSummary, RESULT_LABEL, scheduledItems,
  type DayResult,
} from '@/lib/calendar';
import { isClosedDate } from '@/lib/closing';
import { dayLabel, hoursLabel, scheduleLabel, seoulToday, shiftTimes } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useViewSize, VIEW_SIZE_KEYS, type ViewSize } from '@/lib/viewSize';

const WEEKDAYS = ['월', '화', '수', '목', '금', '토', '일'];

const RESULT_STYLE: Record<DayResult, { cell: string; dot: string }> = {
  normal: { cell: 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-400', dot: 'bg-emerald-500' },
  warning: { cell: 'bg-amber-500/10 text-amber-700 dark:text-amber-400', dot: 'bg-amber-500' },
  absent: { cell: 'bg-destructive/10 text-destructive', dot: 'bg-destructive' },
  unscheduled: { cell: 'bg-sky-500/10 text-sky-700 dark:text-sky-400', dot: 'bg-sky-500' },
};

/**
 * 보기 크기별 칸 높이·글자 크기. 모바일(sm 미만)은 크기와 무관하게 기존 모양(색 점)으로 보인다.
 * busy: 근무가 있는 칸, idle: 빈 칸 (근무 없는 줄은 낮아져 한 화면에 더 들어온다)
 */
const CALENDAR_SIZE: Record<ViewSize, { busy: string; idle: string; day: string; chip: string }> = {
  small: { busy: 'sm:min-h-20', idle: 'sm:min-h-14', day: 'h-6 w-6 text-xs', chip: 'text-[0.65rem]' },
  medium: { busy: 'sm:min-h-24', idle: 'sm:min-h-16', day: 'h-6 w-6 text-xs sm:h-7 sm:w-7 sm:text-sm', chip: 'text-xs' },
  large: { busy: 'sm:min-h-28', idle: 'sm:min-h-20', day: 'h-6 w-6 text-xs sm:h-8 sm:w-8 sm:text-base', chip: 'text-sm' },
};

const scheduleText = (i: WorkItem) =>
  i.scheduledStartAt && i.scheduledEndAt
    ? scheduleLabel({ startAt: i.scheduledStartAt, endAt: i.scheduledEndAt, breakMinutes: i.breakMinutes ?? 0 })
    : '일정 외 근무';

/**
 * 내 근무 월간 달력. 내 근무 기록 API 하나로 격자에 보이는 날(최대 6주, 42일)을 불러온다.
 * - 출퇴근 기록이 있거나 결근이면: 근태 결과 색 (날짜와 무관, 오늘 퇴근한 근무도)
 * - 출근 전이고 일정 종료 전이면: 근무 시간 칩 (야간은 +1)
 * - 모바일(sm 미만): 칸에는 색 점만, 내용은 아래 상세에서
 * refreshKey가 바뀌면(출근·퇴근 후) 다시 불러온다
 */
export function WorkCalendar({ storeId, refreshKey }: { storeId: number; refreshKey: number }) {
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [month, setMonth] = useState(() => monthOf(today));
  const [selected, setSelected] = useState(today);
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [closed, setClosed] = useState<ClosedPeriod[]>([]);
  const [error, setError] = useState<ErrorView | null>(null);
  const [viewSize, setViewSize] = useViewSize(VIEW_SIZE_KEYS.workCalendar);
  const size = CALENDAR_SIZE[viewSize];
  const grid = monthGrid(month);

  useEffect(() => {
    let ignore = false;
    const days = monthGrid(month);
    const [from, to] = [days[0], days[days.length - 1]];
    Promise.all([getMyRecords(storeId, from, to), getClosedPeriodsBetween(storeId, from, to)])
      .then(([records, periods]) => {
        if (ignore) return;
        setItems(records);
        setClosed(periods);
      })
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setItems([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, month, refreshKey]);

  const moveTo = (target: string) => {
    setError(null);
    setItems(null);
    setMonth(target);
    // 이번 달로 오면 오늘, 다른 달이면 1일을 선택
    setSelected(target === monthOf(today) ? today : `${target}-01`);
  };

  const byDate = itemsByDate(items ?? []);
  const summary = monthSummary(items ?? [], month);
  const selectedItems = byDate.get(selected) ?? [];

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <button type="button" aria-label="이전 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, -1))}>
            <ChevronLeft className="h-4 w-4" />
          </button>
          <span data-testid="calendar-month" className="min-w-24 text-center font-semibold tabular-nums">{monthLabel(month)}</span>
          <button type="button" aria-label="다음 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, 1))}>
            <ChevronRight className="h-4 w-4" />
          </button>
          {month !== monthOf(today) && (
            <button type="button" className={buttonStyles.secondary} onClick={() => moveTo(monthOf(today))}>이번 달</button>
          )}
        </div>
        <div className="flex flex-wrap items-center gap-3">
          {items && (
            <p data-testid="calendar-summary" className="flex flex-wrap gap-x-3 gap-y-1 text-sm">
              <span>실근무 <span className="font-semibold tabular-nums">{hoursLabel(summary.workMinutes)}</span></span>
              <span>지각 <span className="font-semibold tabular-nums">{summary.late}</span></span>
              <span>조퇴 <span className="font-semibold tabular-nums">{summary.earlyLeave}</span></span>
              <span>결근 <span className="font-semibold tabular-nums">{summary.absent}</span></span>
            </p>
          )}
          <ViewSizeToggle label="달력 보기 크기" value={viewSize} onChange={setViewSize} />
        </div>
      </div>

      <FormError message={error?.message} details={error?.details} />

      <div aria-label={`${monthLabel(month)} 근무 달력`} className={items === null ? 'opacity-50' : ''}>
        <div aria-hidden className="grid grid-cols-7 text-center text-xs font-medium text-muted-foreground">
          {WEEKDAYS.map((w, i) => (
            <div key={w} className={`py-1.5 ${i === 6 ? 'text-destructive/70' : ''}`}>{w}</div>
          ))}
        </div>
        <div className="grid grid-cols-7 gap-1">
          {grid.map((date) => {
            const dayItems = byDate.get(date) ?? [];
            const inMonth = monthOf(date) === month;
            // 출퇴근 기록이 있거나 결근이면 결과 색, 출근 전·종료 전인 일정은 예정 칩 (날짜와 무관)
            const result = dayResult(dayItems);
            const upcoming = scheduledItems(dayItems);
            const isToday = date === today;
            const isSelected = date === selected;
            const locked = isClosedDate(date, closed);
            return (
              <button key={date} type="button" aria-pressed={isSelected}
                aria-label={`${dayLabel(date)}${isToday ? ' 오늘' : ''}${locked ? ' 근태 마감됨' : ''}${result ? ` ${RESULT_LABEL[result]}` : ''}${upcoming.length > 0 ? ` 예정 근무 ${upcoming.length}건` : ''}`}
                onClick={() => setSelected(date)}
                className={`flex min-h-11 flex-col items-stretch gap-1 rounded-xl p-1 text-left transition-colors sm:p-1.5 ${
                  // 근무가 있는 칸만 높게: 일정 없는 줄은 낮아져 한 화면에 더 들어온다
                  dayItems.length > 0 ? size.busy : size.idle
                } ${
                  result ? RESULT_STYLE[result].cell : 'hover:bg-foreground/5'
                } ${inMonth ? '' : 'opacity-40'} ${isSelected ? 'ring-2 ring-violet-500' : ''}`}>
                <span className="flex items-center justify-center gap-0.5 sm:justify-start">
                  <span className={`flex ${size.day} items-center justify-center rounded-full tabular-nums ${
                    isToday ? 'bg-violet-600 font-semibold text-white' : ''
                  }`}>
                    {Number(date.slice(8))}
                  </span>
                  {locked && <Lock data-testid="calendar-locked" aria-hidden className="hidden h-3 w-3 opacity-60 sm:block" />}
                </span>

                {/* 모바일: 색 점만 */}
                {dayItems.length > 0 && (
                  <span className="flex justify-center gap-0.5 sm:hidden">
                    <span className={`h-1.5 w-1.5 rounded-full ${result ? RESULT_STYLE[result].dot : 'bg-violet-500'}`} />
                  </span>
                )}

                {/* 데스크톱: 예정 근무는 시간 칩, 결과가 있으면 결과 문구 */}
                <span className="hidden flex-col gap-0.5 sm:flex">
                  {upcoming.map((i) => {
                    if (!i.scheduledStartAt || !i.scheduledEndAt) return null;
                    const { start, end } = shiftTimes(i.scheduledStartAt, i.scheduledEndAt);
                    const overnight = i.scheduledEndAt.slice(0, 10) !== date;
                    return (
                      <span key={`${i.scheduleId}-${i.attendanceId}`}
                        className={`truncate rounded-md bg-violet-500/10 px-1 ${size.chip} font-medium tabular-nums text-violet-700 dark:text-violet-300`}>
                        {start}–{end}{overnight && <sup className="ml-0.5 text-violet-500">+1</sup>}
                      </span>
                    );
                  })}
                  {result && <span className={`truncate ${size.chip} font-medium`}>{RESULT_LABEL[result]}</span>}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      <Legend />

      <section data-testid="calendar-detail" className="flex flex-col gap-2 rounded-2xl border border-border p-4">
        <h3 className="flex items-center gap-1.5 text-sm font-semibold">
          {dayLabel(selected)}{selected === today && ' · 오늘'}
          {isClosedDate(selected, closed) && (
            <span className="flex items-center gap-1 rounded-full bg-foreground/5 px-2 py-0.5 text-xs font-medium text-muted-foreground">
              <Lock className="h-3 w-3" /> 근태 마감
            </span>
          )}
        </h3>
        {selectedItems.length === 0 ? (
          <p className="text-sm text-muted-foreground">근무 일정이 없어요.</p>
        ) : (
          <ul className="flex flex-col divide-y divide-border">
            {selectedItems.map((i) => (
              <li key={`${i.scheduleId}-${i.attendanceId}`} className="flex flex-col gap-1.5 py-2.5 text-sm first:pt-0 last:pb-0">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span className="font-medium tabular-nums">{scheduleText(i)}</span>
                  <StatusBadge status={i.status} />
                  <FlagBadges item={i} />
                </div>
                <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-0.5 text-muted-foreground">
                  <dt>출근</dt><dd className="tabular-nums text-foreground">{i.clockInAt ? clockTime(i.clockInAt) : '-'}</dd>
                  <dt>퇴근</dt><dd className="tabular-nums text-foreground">{i.clockOutAt ? clockTime(i.clockOutAt) : '-'}</dd>
                  <dt>휴게</dt><dd className="tabular-nums text-foreground">{i.breakMinutes ? hoursLabel(i.breakMinutes) : '-'}</dd>
                  <dt>실근무</dt><dd className="tabular-nums text-foreground">{i.workMinutes !== null ? hoursLabel(i.workMinutes) : '-'}</dd>
                </dl>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}

function Legend() {
  return (
    <ul className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-muted-foreground">
      {(Object.keys(RESULT_LABEL) as DayResult[]).map((r) => (
        <li key={r} className="flex items-center gap-1.5">
          <span className={`h-2 w-2 rounded-full ${RESULT_STYLE[r].dot}`} /> {RESULT_LABEL[r]}
        </li>
      ))}
      <li className="flex items-center gap-1.5"><span className="h-2 w-2 rounded-full bg-violet-500" /> 예정 근무</li>
    </ul>
  );
}
