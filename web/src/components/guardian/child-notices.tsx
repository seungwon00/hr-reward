import React, { useEffect, useState } from 'react';
import {
  cancelNotice, getChildNotices, sendNotice, type AttendanceNotice, type AttendanceNoticeType,
} from '@/api/attendanceNotice';
import type { ErrorView } from '@/api/errorMessage';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { StatusNotice } from '@/components/ui/status-notice';
import { NOTICE_STATUS_LABEL, NOTICE_TYPE_LABEL, noticeDateRange, noticeSummary } from '@/lib/attendanceNotice';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

const TYPES: AttendanceNoticeType[] = ['ABSENT', 'LATE', 'EARLY_LEAVE'];

/**
 * 보호자 → 학원 출석 연락: 결석해요 / 늦어요 / 일찍 가요 + 날짜(오늘~30일 뒤, 수업 있는 날). 사유 칸은 없다.
 * 처리 전에는 취소할 수 있다. canSend: 수강 중일 때만 (퇴원한 자녀는 지난 연락만 본다)
 */
export function ChildNotices({ studentId, today, canSend }: { studentId: number; today: string; canSend: boolean }) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [notices, setNotices] = useState<AttendanceNotice[] | null>(null);
  const [type, setType] = useState<AttendanceNoticeType>('ABSENT');
  const [date, setDate] = useState(today);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [version, setVersion] = useState(0);
  const range = noticeDateRange(today);

  useEffect(() => {
    let ignore = false;
    getChildNotices(studentId)
      .then((list) => !ignore && setNotices(list))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, studentId, version]);

  const run = async (action: () => Promise<unknown>, message: string) => {
    setBusy(true);
    setError(null);
    setDone(null);
    try {
      await action();
      setDone(message);
      setVersion((v) => v + 1);
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const send = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void run(() => sendNotice(studentId, type, date), `${noticeSummary({ type, date })} 연락을 보냈어요. 학원이 확인하면 알림으로 알려 드려요.`);
  };

  const cancel = async (n: AttendanceNotice) => {
    if (!(await confirm({ title: `${noticeSummary(n)} 연락을 취소할까요?`, confirmLabel: '연락 취소' }))) return;
    void run(() => cancelNotice(studentId, n.noticeId), `${noticeSummary(n)} 연락을 취소했어요.`);
  };

  return (
    <Section title="학원에 출석 연락" description="결석·지각·조퇴를 미리 알려요. 이유는 적지 않아요.">
      {confirmDialog}
      <div className="flex flex-col gap-4" data-testid="child-notices">
        {done && <StatusNotice key={done}>{done}</StatusNotice>}
        <FormError message={error?.message} details={error?.details} />
        {canSend && (
          <form className="flex flex-col gap-3" onSubmit={send} aria-label="출석 연락 보내기">
            <fieldset className="flex flex-col gap-1.5">
              <legend className="text-sm font-medium text-muted-foreground">무엇을 알릴까요?</legend>
              <div className="flex flex-wrap gap-2">
                {TYPES.map((t) => (
                  <label key={t} className="flex cursor-pointer items-center gap-2 rounded-xl border border-border px-3 py-2 text-sm has-[:checked]:border-violet-500 has-[:checked]:bg-violet-500/10">
                    <input type="radio" name="notice-type" value={t} checked={type === t} onChange={() => setType(t)} />
                    {NOTICE_TYPE_LABEL[t]}
                  </label>
                ))}
              </div>
            </fieldset>
            <div className="flex flex-wrap items-end gap-3">
              <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
                <label htmlFor="notice-date">날짜 (수업 있는 날)</label>
                <input id="notice-date" type="date" required min={range.min} max={range.max} value={date}
                  onChange={(e) => setDate(e.target.value)}
                  className="rounded-xl border border-border bg-background px-3 py-2 text-foreground" />
              </div>
              <button type="submit" disabled={busy || date === ''} className={buttonStyles.primarySmall}>연락 보내기</button>
            </div>
          </form>
        )}
        {notices === null && !error && <LoadingBlock lines={2} />}
        {notices?.length === 0 && <p className="text-sm text-muted-foreground">보낸 연락이 없어요.</p>}
        <ul className="flex flex-col gap-2">
          {notices?.map((n) => (
            <li key={n.noticeId} data-testid="child-notice"
              className="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-2xl border border-border px-3 py-2 text-sm">
              <span className="font-medium">{noticeSummary(n)}</span>
              <span className="text-xs text-muted-foreground">{NOTICE_STATUS_LABEL[n.status]}</span>
              {n.status === 'PENDING' && (
                <button type="button" disabled={busy} className={`${buttonStyles.secondary} ml-auto`}
                  aria-label={`${noticeSummary(n)} 연락 취소`} onClick={() => void cancel(n)}>취소</button>
              )}
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}
