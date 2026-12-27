import { useCallback, useEffect, useMemo, useState } from 'react';
import { getScheduleYearSummary } from '@/api/schedule';
import { getMembers, type StoreMember } from '@/api/store';
import type { CalendarView } from '@/components/calendar/calendar-header';
import { YearGrid, YearHeader, type YearLegendItem } from '@/components/calendar/year-grid';
import { INPUT } from '@/components/coupon/coupon-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { LoadingBlock } from '@/components/ui/skeleton';
import { seoulToday } from '@/lib/schedule';
import { useOrgTerms } from '@/lib/useOrgTerms';
import { useYearCalendar, useYearParam } from '@/lib/useYearCalendar';
import { holidayWorkDays, holidayWorkLine, scheduleYearDays } from '@/lib/yearCalendar';

/**
 * 근무표 연간 보기 (사장님·매니저). 주소 ?view=year&year=2026.
 * 직원을 고르면 그 직원 근무일만 칠하고 "올해 공휴일 근무 N일" 한 줄. 날짜를 누르면 그 주, 월 이름을 누르면 그 달 범위로
 */
export function ScheduleYearView<K extends string>({ storeId, views, view, onViewChange, onPickWeek, onPickMonth, onBack }: {
  storeId: number;
  /** 데스크톱 보기 전환 (직원별 / 시간대 / 연간). 모바일은 넘기지 않고 onBack 버튼으로 돌아간다 */
  views?: readonly CalendarView<K>[];
  view?: K;
  onViewChange?: (key: K) => void;
  onPickWeek: (date: string) => void;
  onPickMonth: (month: string) => void;
  onBack?: () => void;
}) {
  const terms = useOrgTerms();
  const today = seoulToday();
  const [year, setYear] = useYearParam();
  const [members, setMembers] = useState<StoreMember[]>([]);
  const [memberId, setMemberId] = useState<number | null>(null);
  const load = useCallback((y: number) => getScheduleYearSummary(storeId, y, memberId), [memberId, storeId]);
  const { holidays, summary, noHolidayData, bounds, thisYear, error } = useYearCalendar(year, setYear, load);

  useEffect(() => {
    getMembers(storeId, 'ACTIVE').then(setMembers).catch(() => undefined);
  }, [storeId]);

  const days = useMemo(() => scheduleYearDays(summary), [summary]);
  const memberName = members.find((m) => m.memberId === memberId)?.name;
  const legend: YearLegendItem[] = memberId === null
    ? [{ kind: 'none', label: '근무 없음' }, { kind: 'low', label: '1~2명' }, { kind: 'high', label: '3명 이상' },
      { kind: 'holiday', label: '공휴일' }, { kind: 'sunday', label: '일요일' }]
    : [{ kind: 'low', label: `${memberName ?? terms.member} 근무일` }, { kind: 'holiday', label: '공휴일' }, { kind: 'sunday', label: '일요일' }];

  const filter = (
    <label htmlFor="year-member-filter" className="flex items-center gap-2 text-sm text-muted-foreground">
      <span className="whitespace-nowrap">{terms.member}</span>
      <select id="year-member-filter" value={memberId ?? ''}
        onChange={(e) => setMemberId(e.target.value === '' ? null : Number(e.target.value))}
        className={`${INPUT} py-1.5 text-foreground`}>
        <option value="">전체</option>
        {members.map((m) => <option key={m.memberId} value={m.memberId}>{m.name}</option>)}
      </select>
    </label>
  );

  return (
    <div className="flex flex-col gap-4" data-testid="schedule-year-view">
      <YearHeader testId="schedule-year-header" year={year} bounds={bounds} thisYear={thisYear} onYearChange={setYear}
        views={views} view={view} onViewChange={onViewChange} viewsLabel="근무표 보기" actions={filter} />
      {onBack && (
        <button type="button" data-testid="year-back" className={`${buttonStyles.secondary} self-center`} onClick={onBack}>
          주간 근무표로
        </button>
      )}
      <FormError message={error?.message} details={error?.details} />
      {memberId !== null && summary && (
        <p data-testid="holiday-work-summary" role="status" className="rounded-2xl bg-violet-500/10 px-4 py-2 text-sm text-violet-700 dark:text-violet-300">
          {memberName} · {holidayWorkLine(year, thisYear, holidayWorkDays(days.keys(), holidays))}
        </p>
      )}
      {noHolidayData && <p data-testid="no-holiday-data" className="text-sm text-muted-foreground">이 해의 공휴일 정보가 없어요.</p>}
      {summary === null && !error && <LoadingBlock />}
      {summary && (
        <YearGrid year={year} today={today} label={`${year}년 근무 연간 달력`} holidays={holidays} days={days}
          closedMonths={summary.closedMonths} showCounts={memberId === null} legend={legend}
          onSelectDate={onPickWeek} onSelectMonth={onPickMonth} />
      )}
    </div>
  );
}
