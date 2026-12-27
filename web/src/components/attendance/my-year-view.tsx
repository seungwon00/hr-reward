import { useCallback, useMemo, useState } from 'react';
import { Link } from 'react-router';
import { getMyScheduleYearSummary } from '@/api/schedule';
import { YearGrid, YearHeader, type YearDay } from '@/components/calendar/year-grid';
import { FormError } from '@/components/ui/auth-shared';
import { LoadingBlock } from '@/components/ui/skeleton';
import { hoursLabel, seoulToday } from '@/lib/schedule';
import { useYearCalendar } from '@/lib/useYearCalendar';
import { holidayWorkDays, holidayWorkLine } from '@/lib/yearCalendar';

/**
 * 내 근무 연간 달력 (본인 근무만, 역할 무관). 근무한 날을 칠하고 "올해 공휴일 근무 N일" 한 줄.
 * lessonsLink: 학원 강사면 "내 수업 연간 보기" 링크 (근무 일정과 수업은 따로 본다)
 */
export function MyYearView({ storeId, lessonsLink }: { storeId: number; lessonsLink?: string }) {
  const today = seoulToday();
  const [year, setYear] = useState(() => Number(today.slice(0, 4)));
  const load = useCallback((y: number) => getMyScheduleYearSummary(storeId, y), [storeId]);
  const { holidays, summary, noHolidayData, bounds, thisYear, error } = useYearCalendar(year, setYear, load);

  const days = useMemo(() => new Map<string, YearDay>((summary?.days ?? []).map((d) => [d.date, {
    count: d.shiftCount,
    label: `근무 ${d.shiftCount}건 · ${hoursLabel(d.minutes)}`,
  }])), [summary]);

  return (
    <div className="flex flex-col gap-4" data-testid="my-year-view">
      <YearHeader testId="my-year-header" year={year} bounds={bounds} thisYear={thisYear} onYearChange={setYear}
        actions={lessonsLink && (
          <Link to={lessonsLink} data-testid="my-lessons-year-link" className="text-sm font-medium text-violet-600 hover:underline">
            내 수업 연간 보기
          </Link>
        )} />
      <FormError message={error?.message} details={error?.details} />
      {summary && (
        <p data-testid="holiday-work-summary" className="text-sm text-muted-foreground">
          {holidayWorkLine(year, thisYear, holidayWorkDays(days.keys(), holidays))}
        </p>
      )}
      {noHolidayData && <p data-testid="no-holiday-data" className="text-sm text-muted-foreground">이 해의 공휴일 정보가 없어요.</p>}
      {summary === null && !error && <LoadingBlock />}
      {summary && (
        <YearGrid year={year} today={today} label={`${year}년 내 근무 연간 달력`} holidays={holidays} days={days}
          closedMonths={summary.closedMonths} showCounts={false}
          legend={[{ kind: 'low', label: '근무한 날' }, { kind: 'holiday', label: '공휴일' }, { kind: 'sunday', label: '일요일' }]} />
      )}
    </div>
  );
}
