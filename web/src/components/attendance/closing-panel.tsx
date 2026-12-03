import { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, ChevronLeft, ChevronRight, Lock } from 'lucide-react';
import { cancelClosing, closeMonth, getClosingMonth, type ClosingMonth } from '@/api/closing';
import type { ErrorView } from '@/api/errorMessage';
import { RewardReview } from '@/components/attendance/reward-review';
import { StatusBadge } from '@/components/attendance/work-badges';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { clockTime } from '@/lib/attendance';
import { addMonths, monthLabel, monthOf } from '@/lib/calendar';
import { dateTimeLabel, totalMissingClockOuts } from '@/lib/closing';
import { hoursLabel, seoulToday, shiftLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

/**
 * 근태 마감: 월 선택 → 직원별 요약 미리보기 → 확인 후 마감.
 * 마감·취소 버튼은 OWNER에게만 보인다 (최종 판단은 서버). 기본 월은 지난달
 */
export function ClosingPanel({ storeId, isOwner, tabs }: { storeId: number; isOwner: boolean; tabs: React.ReactNode }) {
  const handleError = useApiErrorHandler();
  const [month, setMonth] = useState(() => addMonths(monthOf(seoulToday()), -1));
  const [data, setData] = useState<ClosingMonth | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let ignore = false;
    getClosingMonth(storeId, month)
      .then((result) => !ignore && setData(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, month]);

  const moveTo = (target: string) => {
    setError(null);
    setData(null);
    setMonth(target);
  };

  const run = useCallback(async (action: () => Promise<ClosingMonth>) => {
    setError(null);
    setBusy(true);
    try {
      setData(await action());
    } catch (e) {
      setError(handleError(e));
      // 진행 중 근무가 새로 생겼을 수 있으니 미리보기를 다시 불러온다
      getClosingMonth(storeId, month).then(setData).catch(() => undefined);
    } finally {
      setBusy(false);
    }
  }, [handleError, storeId, month]);

  const close = () => {
    if (!window.confirm(`${monthLabel(month)} 근태를 마감할까요?\n마감하면 이 달의 일정을 등록·수정·삭제할 수 없고, 지금 요약이 보상 판정 기준으로 저장돼요.`)) return;
    void run(() => closeMonth(storeId, month));
  };

  const cancel = () => {
    if (!window.confirm(`${monthLabel(month)} 마감을 취소할까요? 취소 이력은 남아요.`)) return;
    void run(() => cancelClosing(storeId, month));
  };

  const action = (
    <div className="flex flex-wrap items-center gap-2">
      {tabs}
      <div className="flex items-center gap-1">
        <button type="button" aria-label="이전 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, -1))}>
          <ChevronLeft className="h-4 w-4" />
        </button>
        <span data-testid="closing-month" className="min-w-24 text-center text-sm font-semibold tabular-nums">{monthLabel(month)}</span>
        <button type="button" aria-label="다음 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, 1))}>
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>
    </div>
  );

  const missing = data ? totalMissingClockOuts(data.summaries) : 0;

  return (
    <Panel title="근태 마감" action={action}>
      <div className="flex flex-col gap-5">
        <FormError message={error?.message} details={error?.details} />
        {data === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {data && (
          <>
            <StatusLine data={data} isOwner={isOwner} busy={busy} onClose={close} onCancel={cancel} />

            {data.status === 'CLOSED' && (
              <RewardReview key={data.closing?.closingId} storeId={storeId} month={month} isOwner={isOwner}
                onChanged={() => getClosingMonth(storeId, month).then(setData).catch(() => undefined)} />
            )}

            {data.blockers.length > 0 && (
              <div role="alert" className="flex flex-col gap-2 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
                <p className="flex items-center gap-1.5 font-medium">
                  <AlertTriangle className="h-4 w-4" /> 아직 끝나지 않은 근무 {data.blockers.length}건이 있어 마감할 수 없어요.
                </p>
                <p className="text-xs">퇴근하거나 퇴근 가능 시간(일정 종료 6시간 뒤, 일정 외 근무는 출근 16시간 뒤)이 지나면 마감할 수 있어요.</p>
                <ul className="flex flex-col gap-1">
                  {data.blockers.map((b) => (
                    <li key={`${b.scheduleId ?? 'u'}-${b.attendanceId ?? 'n'}`} className="flex flex-wrap items-center gap-1.5">
                      <span className="font-medium">{b.memberName}</span>
                      <StatusBadge status={b.status} />
                      <span className="tabular-nums text-xs">
                        {b.scheduledStartAt && b.scheduledEndAt ? shiftLabel(b.scheduledStartAt, b.scheduledEndAt) : '일정 외 근무'}
                        {b.clockInAt && ` · 출근 ${clockTime(b.clockInAt)}`}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            {data.status !== 'CLOSED' && missing > 0 && (
              <p data-testid="missing-warning" className="rounded-2xl bg-destructive/10 px-4 py-3 text-sm text-destructive">
                미퇴근 기록 {missing}건이 있어요. 미퇴근은 실근무 0분으로 집계되고, 마감 후에는 바뀌지 않아요.
              </p>
            )}

            <SummaryTable data={data} />
            <History data={data} />
          </>
        )}
      </div>
    </Panel>
  );
}

function StatusLine({ data, isOwner, busy, onClose, onCancel }: {
  data: ClosingMonth;
  isOwner: boolean;
  busy: boolean;
  onClose: () => void;
  onCancel: () => void;
}) {
  if (data.status === 'CLOSED' && data.closing) {
    return (
      <div className="flex flex-wrap items-center gap-3">
        <span data-testid="closed-badge" className="flex items-center gap-1 rounded-full bg-violet-500/10 px-3 py-1 text-sm font-medium text-violet-700 dark:text-violet-300">
          <Lock className="h-3.5 w-3.5" /> 마감됨
        </span>
        <span className="text-sm text-muted-foreground">
          {dateTimeLabel(data.closing.closedAt)} · {data.closing.closedByName}
        </span>
        {isOwner && data.cancelable && (
          <button type="button" disabled={busy} className={buttonStyles.danger} onClick={onCancel}>
            {busy ? '처리 중...' : '마감 취소'}
          </button>
        )}
        {isOwner && !data.cancelable && (data.rewards?.approved ?? 0) > 0 && (
          <span className="text-xs text-muted-foreground">보상이 지급된 마감은 취소할 수 없어요.</span>
        )}
      </div>
    );
  }
  if (data.status === 'NOT_ENDED') {
    return <p className="text-sm text-muted-foreground">이번 달과 이후 달은 달이 끝난 뒤 마감할 수 있어요. 아래는 지금까지의 요약이에요.</p>;
  }
  return (
    <div className="flex flex-wrap items-center gap-3">
      <span className="text-sm text-muted-foreground">마감 전 미리보기 · 마감하면 이 요약이 그대로 저장돼요.</span>
      {isOwner && (
        <button type="button" disabled={busy || !data.closable} className={buttonStyles.primarySmall} onClick={onClose}>
          {busy ? '처리 중...' : '마감하기'}
        </button>
      )}
    </div>
  );
}

const COLUMNS: { label: string; value: (s: ClosingMonth['summaries'][number]) => string | number }[] = [
  { label: '일정', value: (s) => s.scheduleCount },
  { label: '출근일', value: (s) => s.workDayCount },
  { label: '실근무', value: (s) => hoursLabel(s.workMinutes) },
  { label: '지각', value: (s) => s.lateCount },
  { label: '조퇴', value: (s) => s.earlyLeaveCount },
  { label: '결근', value: (s) => s.absentCount },
  { label: '미퇴근', value: (s) => s.missingClockOutCount },
  { label: '일정 외', value: (s) => s.unscheduledCount },
];

function SummaryTable({ data }: { data: ClosingMonth }) {
  if (data.summaries.length === 0) {
    return <p className="text-sm text-muted-foreground">이 달에 근무 일정이나 출근 기록이 없어요.</p>;
  }
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[40rem] border-collapse text-sm">
        <thead>
          <tr className="text-left text-muted-foreground">
            <th className="p-2 font-medium">직원</th>
            {COLUMNS.map((c) => <th key={c.label} className="p-2 text-right font-medium">{c.label}</th>)}
          </tr>
        </thead>
        <tbody>
          {data.summaries.map((s) => (
            <tr key={s.memberId} data-testid="closing-summary-row" className="border-t border-border">
              <td className="p-2 font-medium">
                {s.memberName}
                {s.memberStatus === 'LEFT' && <span className="ml-1.5 text-xs font-normal text-muted-foreground">퇴사</span>}
              </td>
              {COLUMNS.map((c) => (
                <td key={c.label} className={`p-2 text-right tabular-nums ${
                  c.label === '미퇴근' && s.missingClockOutCount > 0 ? 'font-semibold text-destructive' : ''
                }`}>
                  {c.value(s)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function History({ data }: { data: ClosingMonth }) {
  if (data.history.length === 0) return null;
  return (
    <section className="flex flex-col gap-1.5">
      <h3 className="text-sm font-medium text-muted-foreground">마감 이력</h3>
      <ul className="flex flex-col gap-1 text-sm">
        {data.history.map((h) => (
          <li key={h.closingId} data-testid="closing-history" className="tabular-nums">
            마감 {dateTimeLabel(h.closedAt)} · {h.closedByName}
            {h.cancelledAt && (
              <span className="text-muted-foreground"> → 취소 {dateTimeLabel(h.cancelledAt)} · {h.cancelledByName}</span>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
