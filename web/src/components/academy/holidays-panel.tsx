import React, { useCallback, useEffect, useState } from 'react';
import { createHoliday, deleteHoliday, getHolidays, type AcademyClass, type AcademyHoliday } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { buttonStyles } from '@/components/ui/button-styles';
import { addDays, dayLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 휴원(학원 전체)·휴강(반). 오늘부터 90일 동안의 목록
export function HolidaysPanel({ storeId, classes, today }: { storeId: number; classes: AcademyClass[]; today: string }) {
  const handleError = useApiErrorHandler();
  const [holidays, setHolidays] = useState<AcademyHoliday[] | null>(null);
  const [date, setDate] = useState(today);
  const [classId, setClassId] = useState<number | ''>('');
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const to = addDays(today, 90);

  const load = useCallback(() => getHolidays(storeId, today, to).then(setHolidays)
    .catch((e: unknown) => setError(handleError(e))), [handleError, storeId, to, today]);

  useEffect(() => {
    void load();
  }, [load]);

  const run = async (action: () => Promise<unknown>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
      await load();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const add = (event: React.FormEvent) => {
    event.preventDefault();
    void run(async () => {
      await createHoliday(storeId, { date, classId: classId === '' ? null : classId, ...(reason.trim() && { reason: reason.trim() }) });
      setReason('');
    });
  };

  return (
    <Section id="academy-holidays" title="휴원·휴강" description="휴원·휴강한 날은 학생 출석에서 결석으로 보지 않아요.">
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        <form className="flex flex-wrap items-end gap-3" onSubmit={add}>
          <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            <label htmlFor="holiday-date">날짜</label>
            <input id="holiday-date" type="date" value={date} onChange={(e) => setDate(e.target.value)} required className={`${INPUT} text-foreground`} />
          </div>
          <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            <label htmlFor="holiday-class">대상</label>
            <select id="holiday-class" value={classId} onChange={(e) => setClassId(e.target.value === '' ? '' : Number(e.target.value))}
              className={`${INPUT} text-foreground`}>
              <option value="">학원 전체 (휴원)</option>
              {classes.map((c) => <option key={c.classId} value={c.classId}>{c.name} (휴강)</option>)}
            </select>
          </div>
          <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            <label htmlFor="holiday-reason">사유 (선택)</label>
            <input id="holiday-reason" value={reason} onChange={(e) => setReason(e.target.value)} maxLength={50} placeholder="예: 추석 연휴"
              className={`${INPUT} text-foreground`} />
          </div>
          <button type="submit" disabled={busy} className={buttonStyles.primarySmall}>추가</button>
        </form>
        {holidays === null && !error && <LoadingBlock lines={2} />}
        {holidays?.length === 0 && <p className="text-sm text-muted-foreground">앞으로 90일 동안 휴원·휴강이 없어요.</p>}
        <ul className="flex flex-col divide-y divide-border text-sm">
          {holidays?.map((h) => (
            <li key={h.holidayId} className="flex items-center gap-3 py-2">
              <span className="w-24 font-medium">{dayLabel(h.date)}</span>
              <span>{h.className ? `${h.className} 휴강` : '학원 전체 휴원'}</span>
              {h.reason && <span className="text-muted-foreground">{h.reason}</span>}
              <button type="button" disabled={busy} className={`${buttonStyles.secondary} ml-auto`}
                onClick={() => void run(() => deleteHoliday(storeId, h.holidayId))}>
                지우기
              </button>
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}
