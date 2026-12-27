import { useEffect, useState } from 'react';
import {
  confirmNotice, getNoticesOfDate, getNoticesOfStudent, rejectNotice, type AttendanceNotice,
} from '@/api/attendanceNotice';
import type { ErrorView } from '@/api/errorMessage';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { StatusNotice } from '@/components/ui/status-notice';
import { confirmEffect, NOTICE_STATUS_LABEL, NOTICE_TYPE_LABEL, NOTICE_TYPE_SHORT } from '@/lib/attendanceNotice';
import { dayLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

const STATUS_CLASS: Record<AttendanceNotice['status'], string> = {
  PENDING: 'bg-amber-500/10 text-amber-700 dark:text-amber-300',
  CONFIRMED: 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-300',
  REJECTED: 'bg-foreground/5 text-muted-foreground',
  CANCELLED: 'bg-foreground/5 text-muted-foreground',
};

/**
 * 보호자 출석 연락 목록 (오늘 출석 화면: 그날 / 학생 상세: 그 학생). 확인·반려는 원장·실장만(canDecide),
 * 강사는 서버가 담당 수업 학생 것만 준다. 결석 확인은 그날 수업을 사유 결석으로 바꾸므로 확인 창에서 알려 준다.
 * onDecided: 확인·반려 뒤 (출석 보드 등을 다시 불러오게)
 */
export function AttendanceNoticesPanel({ storeId, source, canDecide, onDecided }: {
  storeId: number;
  source: { date: string } | { studentId: number };
  canDecide: boolean;
  onDecided?: () => void;
}) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [notices, setNotices] = useState<AttendanceNotice[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [version, setVersion] = useState(0);
  const byDate = 'date' in source;
  const key = byDate ? source.date : source.studentId;

  useEffect(() => {
    let ignore = false;
    (byDate ? getNoticesOfDate(storeId, key as string) : getNoticesOfStudent(storeId, key as number))
      .then((list) => !ignore && setNotices(list))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [byDate, handleError, key, storeId, version]);

  const decide = async (n: AttendanceNotice, accept: boolean) => {
    const what = `${n.studentName} · ${dayLabel(n.date)} ${NOTICE_TYPE_LABEL[n.type]}`;
    const ok = await confirm(accept
      ? { title: `${what} 연락을 확인할까요?`, description: confirmEffect(n.type), confirmLabel: '확인' }
      : { title: `${what} 연락을 반려할까요?`, description: '출석 판정은 바뀌지 않고, 보호자에게 반려됐다고 알려져요.', confirmLabel: '반려', danger: true });
    if (!ok) return;
    setBusy(true);
    setError(null);
    setDone(null);
    try {
      await (accept ? confirmNotice(storeId, n.noticeId) : rejectNotice(storeId, n.noticeId));
      setDone(`${what} 연락을 ${accept ? '확인' : '반려'}했어요.`);
      setVersion((v) => v + 1);
      onDecided?.();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Section title="보호자 출석 연락"
      description={byDate ? '보호자가 미리 알려 준 결석·지각·조퇴예요.' : '보호자가 미리 알려 준 결석·지각·조퇴 (최근 60일부터).'}>
      {confirmDialog}
      <div className="flex flex-col gap-3" data-testid="attendance-notices">
        {done && <StatusNotice key={done}>{done}</StatusNotice>}
        <FormError message={error?.message} details={error?.details} />
        {notices === null && !error && <LoadingBlock lines={2} />}
        {notices?.length === 0 && <p className="text-sm text-muted-foreground">받은 연락이 없어요.</p>}
        <ul className="flex flex-col gap-2">
          {notices?.map((n) => (
            <li key={n.noticeId} data-testid="attendance-notice"
              className="flex flex-wrap items-center gap-x-3 gap-y-1.5 rounded-2xl border border-border px-4 py-3 text-sm">
              <span className="font-medium">{byDate ? n.studentName : dayLabel(n.date)}</span>
              <span>{NOTICE_TYPE_SHORT[n.type]} 연락</span>
              <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${STATUS_CLASS[n.status]}`}>{NOTICE_STATUS_LABEL[n.status]}</span>
              {canDecide && n.status === 'PENDING' && (
                <span className="ml-auto flex gap-1.5">
                  <button type="button" disabled={busy} className={buttonStyles.primarySmall}
                    aria-label={`${n.studentName} ${dayLabel(n.date)} ${NOTICE_TYPE_SHORT[n.type]} 연락 확인`}
                    onClick={() => void decide(n, true)}>확인</button>
                  <button type="button" disabled={busy} className={buttonStyles.secondary}
                    aria-label={`${n.studentName} ${dayLabel(n.date)} ${NOTICE_TYPE_SHORT[n.type]} 연락 반려`}
                    onClick={() => void decide(n, false)}>반려</button>
                </span>
              )}
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}
