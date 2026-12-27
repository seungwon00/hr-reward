import { useCallback, useMemo, useState } from 'react';
import { getAcademyYearSummary, getMyAcademyYearSummary, type AcademyClass } from '@/api/academy';
import type { CalendarView } from '@/components/calendar/calendar-header';
import { YearGrid, YearHeader, type YearDay, type YearLegendItem } from '@/components/calendar/year-grid';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { LoadingBlock } from '@/components/ui/skeleton';
import { teacherOptions } from '@/lib/academy';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { seoulToday } from '@/lib/schedule';
import { useOrgTerms } from '@/lib/useOrgTerms';
import { useYearCalendar, useYearParam } from '@/lib/useYearCalendar';

const LEGEND: YearLegendItem[] = [
  { kind: 'dot', label: `${ACADEMY_WORDS.lesson} 있는 날` },
  { kind: 'academy-closed', label: '휴원' },
  { kind: 'class-closed', label: '휴강' },
  { kind: 'holiday', label: '공휴일' },
  { kind: 'sunday', label: '일요일' },
];

/**
 * 학원 수업 연간 보기. 주소 ?view=year&year=2026.
 * mine: 강사 본인 수업만(내 수업). 아니면 원장·실장 화면이라 강사 필터(주간 시간표와 같은 강사 목록, 담당 없음 제외).
 * onSelectDate가 있으면 날짜를 눌러 휴원·휴강 등록 화면으로 옮긴다
 */
export function LessonYearView<K extends string>({ storeId, classes, mine = false, views, view, onViewChange, onSelectDate }: {
  storeId: number;
  /** 강사 필터 목록용 (원장·실장 화면) */
  classes?: AcademyClass[];
  mine?: boolean;
  views?: readonly CalendarView<K>[];
  view?: K;
  onViewChange?: (key: K) => void;
  onSelectDate?: (date: string) => void;
}) {
  const terms = useOrgTerms();
  const today = seoulToday();
  const [year, setYear] = useYearParam();
  const [teacherId, setTeacherId] = useState<number | null>(null);
  const load = useCallback((y: number) => (mine
    ? getMyAcademyYearSummary(storeId, y)
    : getAcademyYearSummary(storeId, y, teacherId)), [mine, storeId, teacherId]);
  const { holidays, summary, noHolidayData, bounds, thisYear, error } = useYearCalendar(year, setYear, load);

  const days = useMemo(() => new Map<string, YearDay>((summary?.days ?? []).map((d) => [d.date, {
    dot: true,
    label: `${ACADEMY_WORDS.lesson} ${d.sessionCount}회`,
  }])), [summary]);
  // 연간 집계는 강사 id로만 거른다 ("담당 없음"은 주간 시간표에서)
  const options = mine ? [] : teacherOptions(classes ?? []).filter((o) => typeof o.value === 'number');

  const filter = options.length > 0 && (
    <label htmlFor="year-teacher-filter" className="flex items-center gap-2 text-sm text-muted-foreground">
      <span className="whitespace-nowrap">{terms.member}</span>
      <select id="year-teacher-filter" value={teacherId ?? ''}
        onChange={(e) => setTeacherId(e.target.value === '' ? null : Number(e.target.value))}
        className={`${INPUT} py-1.5 text-foreground`}>
        <option value="">전체</option>
        {options.map((o) => <option key={String(o.value)} value={String(o.value)}>{o.label}</option>)}
      </select>
    </label>
  );

  return (
    <div className="flex flex-col gap-4" data-testid="lesson-year-view">
      <YearHeader testId="lesson-year-header" year={year} bounds={bounds} thisYear={thisYear} onYearChange={setYear}
        views={views} view={view} onViewChange={onViewChange} viewsLabel={`${ACADEMY_WORDS.lessonsMenu} 보기`}
        actions={filter || undefined} />
      <FormError message={error?.message} details={error?.details} />
      {noHolidayData && <p data-testid="no-holiday-data" className="text-sm text-muted-foreground">이 해의 공휴일 정보가 없어요.</p>}
      {summary === null && !error && <LoadingBlock />}
      {summary && (
        <YearGrid year={year} today={today} label={`${year}년 ${ACADEMY_WORDS.lesson} 연간 달력`} holidays={holidays} days={days}
          closures={summary.closures} legend={LEGEND} onSelectDate={onSelectDate} />
      )}
    </div>
  );
}
