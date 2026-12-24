import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router';
import type { ErrorView } from '@/api/errorMessage';
import { getHolidays, type Holiday } from '@/api/holidays';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { clampYear, yearBounds, yearOf } from '@/lib/yearCalendar';

/** 주소의 ?year= (없거나 모르는 값이면 올해). 바꾸면 기록을 쌓지 않고 주소만 고친다 */
export function useYearParam(): [number, (year: number) => void] {
  const [params, setParams] = useSearchParams();
  const thisYear = Number(seoulToday().slice(0, 4));
  const year = yearOf(params.get('year'), thisYear);
  const setYear = useCallback((next: number) => setParams((prev) => {
    const updated = new URLSearchParams(prev);
    updated.set('year', String(next));
    return updated;
  }, { replace: true }), [setParams]);
  return [year, setYear];
}

interface YearData<T> {
  year: number;
  holidays: Holiday[];
  lastDataYear: number | null;
  summary: T;
}

/**
 * 연간 달력 데이터: 그 해 공휴일 + 부르는 쪽 요약(load, useCallback으로 넘긴다).
 * 연도 이동 범위(◀ 매장을 만든 해 ~ ▶ 공휴일 데이터 마지막 해)를 알려 주고, 범위 밖 연도로 들어오면 끝으로 옮긴다
 */
export function useYearCalendar<T extends { storeFirstYear: number }>(
  year: number, setYear: (year: number) => void, load: (year: number) => Promise<T>,
) {
  const handleError = useApiErrorHandler();
  const [data, setData] = useState<YearData<T> | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const thisYear = Number(seoulToday().slice(0, 4));

  useEffect(() => {
    let ignore = false;
    Promise.all([getHolidays(year), load(year)])
      .then(([h, summary]) => {
        if (ignore) return;
        setError(null);
        setData({ year, holidays: h.holidays, lastDataYear: h.lastDataYear, summary });
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, load, year]);

  // 다른 해·다른 조건의 데이터가 남아 있으면 불러오는 중으로 본다
  const current = data?.year === year ? data : null;
  const bounds = yearBounds(data?.summary.storeFirstYear, data?.lastDataYear, year, thisYear);

  useEffect(() => {
    if (current && clampYear(year, bounds) !== year) setYear(clampYear(year, bounds));
  }, [bounds, current, setYear, year]);

  return {
    holidays: current?.holidays ?? [],
    summary: current?.summary ?? null,
    /** 그 해 공휴일 데이터가 없으면 true (안내 한 줄) */
    noHolidayData: current !== null && current.holidays.length === 0,
    bounds,
    thisYear,
    error,
  };
}
