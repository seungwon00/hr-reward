import { useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { getMyRecords, type WorkItem } from '@/api/attendance';
import type { ErrorView } from '@/api/errorMessage';
import { FlagBadges, StatusBadge } from '@/components/attendance/work-badges';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { clockTime } from '@/lib/attendance';
import {
  addMonths, dayResult, itemsByDate, monthGrid, monthLabel, monthOf, monthSummary, RESULT_LABEL, type DayResult,
} from '@/lib/calendar';
import { dayLabel, hoursLabel, scheduleLabel, seoulToday, shiftTimes } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const WEEKDAYS = ['월', '화', '수', '목', '금', '토', '일'];

const RESULT_STYLE: Record<DayResult, { cell: string; dot: string }> = {
  normal: { cell: 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-400', dot: 'bg-emerald-500' },
  warning: { cell: 'bg-amber-500/10 text-amber-700 dark:text-amber-400', dot: 'bg-amber-500' },
  absent: { cell: 'bg-destructive/10 text-destructive', dot: 'bg-destructive' },
  unscheduled: { cell: 'bg-sky-500/10 text-sky-700 dark:text-sky-400', dot: 'bg-sky-500' },
};

const scheduleText = (i: WorkItem) =>
  i.scheduledStartAt && i.scheduledEndAt
    ? scheduleLabel({ startAt: i.scheduledStartAt, endAt: i.scheduledEndAt, breakMinutes: i.breakMinutes ?? 0 })
    : '일정 외 근무';

/**
 * 내 근무 월간 달력. 내 근무 기록 API 하나로 앞뒤 달을 포함한 6주(42일)를 불러온다.
 * - 오늘 이후: 근무 시간 칩 (야간은 +1)
 * - 지난 날: 근태 결과 색
 * - 모바일(sm 미만): 칸에는 색 점만, 내용은 아래 상세에서
 * refreshKey가 바뀌면(출근·퇴근 후) 다시 불러온다
 */
export function WorkCalendar({ storeId, refreshKey }: { storeId: number; refreshKey: number }) {
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [month, setMonth] = useState(() => monthOf(today));
  const [selected, setSelected] = useState(today);
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const grid = monthGrid(month);

  useEffect(() => {
    let ignore = false;
    const days = monthGrid(month);
    getMyRecords(storeId, days[0], days[days.length - 1])
      .then((result) => !ignore && setItems(result))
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
        {items && (
          <p data-testid="calendar-summary" className="flex flex-wrap gap-x-3 gap-y-1 text-sm">
            <span>실근무 <span className="font-semibold tabular-nums">{hoursLabel(summary.workMinutes)}</span></span>
            <span>지각 <span className="font-semibold tabular-nums">{summary.late}</span></span>
            <span>결근 <span className="font-semibold tabular-nums">{summary.absent}</span></span>
          </p>
        )}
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
            const past = date < today;
            const result = past ? dayResult(dayItems) : null;
            const isToday = date === today;
            const isSelected = date === selected;
            return (
              <button key={date} type="button" aria-pressed={isSelected}
                aria-label={`${dayLabel(date)}${isToday ? ' 오늘' : ''}${result ? ` ${RESULT_LABEL[result]}` : ''}${dayItems.length > 0 && !past ? ` 근무 ${dayItems.length}건` : ''}`}
                onClick={() => setSelected(date)}
                className={`flex min-h-12 flex-col items-stretch gap-1 rounded-xl p-1 text-left transition-colors sm:min-h-20 sm:p-1.5 ${
                  result ? RESULT_STYLE[result].cell : 'hover:bg-foreground/5'
                } ${inMonth ? '' : 'opacity-40'} ${isSelected ? 'ring-2 ring-violet-500' : ''}`}>
                <span className={`flex h-6 w-6 items-center justify-center self-center rounded-full text-xs tabular-nums sm:self-start ${
                  isToday ? 'bg-violet-600 font-semibold text-white' : ''
                }`}>
                  {Number(date.slice(8))}
                </span>

                {/* 모바일: 색 점만 */}
                {dayItems.length > 0 && (
                  <span className="flex justify-center gap-0.5 sm:hidden">
                    <span className={`h-1.5 w-1.5 rounded-full ${result ? RESULT_STYLE[result].dot : 'bg-violet-500'}`} />
                  </span>
                )}

                {/* 데스크톱: 앞으로의 날은 근무 시간 칩, 지난 날은 결과 문구 */}
                <span className="hidden flex-col gap-0.5 sm:flex">
                  {!past && dayItems.map((i) => {
                    if (!i.scheduledStartAt || !i.scheduledEndAt) return null;
                    const { start, end } = shiftTimes(i.scheduledStartAt, i.scheduledEndAt);
                    const overnight = i.scheduledEndAt.slice(0, 10) !== date;
                    return (
                      <span key={`${i.scheduleId}-${i.attendanceId}`}
                        className="truncate rounded-md bg-violet-500/10 px-1 text-[0.65rem] font-medium tabular-nums text-violet-700 dark:text-violet-300">
                        {start}–{end}{overnight && <sup className="ml-0.5 text-violet-500">+1</sup>}
                      </span>
                    );
                  })}
                  {result && <span className="truncate text-[0.65rem] font-medium">{RESULT_LABEL[result]}</span>}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      <Legend />

      <section data-testid="calendar-detail" className="flex flex-col gap-2 rounded-2xl border border-border p-4">
        <h3 className="text-sm font-semibold">{dayLabel(selected)}{selected === today && ' · 오늘'}</h3>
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
