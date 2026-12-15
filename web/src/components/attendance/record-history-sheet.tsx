import { useEffect, useState } from 'react';
import { getRecordHistory, revertRecord, type RecordHistory } from '@/api/attendance';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from '@/components/ui/sheet';
import { useCorrectionErrorHandler } from '@/components/attendance/use-correction-error';
import { dateTimeLabel } from '@/lib/closing';
import { ACTION_LABEL, rangeLabel, reasonLabel } from '@/lib/correction';
import { useConfirm } from '@/lib/useConfirm';
import { useOrgTerms } from '@/lib/useOrgTerms';

/**
 * "수정됨"을 누르면 보이는 원본·지금 반영된 시각과 이력.
 * canRevert: 사장님·매니저가 마감 전 기록을 볼 때 "원본으로 되돌리기" 버튼 (추가한 기록이면 무효 처리)
 */
export function RecordHistorySheet({ storeId, attendanceId, canRevert, onClose, onReverted }: {
  storeId: number;
  attendanceId: number | null;
  canRevert: boolean;
  onClose: () => void;
  onReverted: (message: string) => void;
}) {
  return (
    <Sheet open={attendanceId !== null} onOpenChange={(open) => !open && onClose()}>
      <SheetContent side="right" className="w-full overflow-y-auto p-6 sm:max-w-md">
        {attendanceId !== null && (
          <HistoryContent key={attendanceId} storeId={storeId} attendanceId={attendanceId} canRevert={canRevert}
            onReverted={onReverted} />
        )}
      </SheetContent>
    </Sheet>
  );
}

function HistoryContent({ storeId, attendanceId, canRevert, onReverted }: {
  storeId: number;
  attendanceId: number;
  canRevert: boolean;
  onReverted: (message: string) => void;
}) {
  const terms = useOrgTerms();
  const handleError = useCorrectionErrorHandler();
  const [history, setHistory] = useState<RecordHistory | null>(null);
  const [confirm, confirmDialog] = useConfirm();
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let ignore = false;
    getRecordHistory(storeId, attendanceId)
      .then((h) => !ignore && setHistory(h))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, attendanceId]);

  const revert = async () => {
    if (!history) return;
    const ok = await confirm(history.source === 'MANUAL'
      ? { title: '추가한 기록을 되돌릴까요?', description: '되돌리면 무효 처리되고 근무에서 빠져요. 이력은 남아요.', confirmLabel: '무효 처리' }
      : {
        title: '처음 찍은 시각으로 되돌릴까요?',
        description: `처음 찍은 시각: ${rangeLabel(history.originalClockInAt, history.originalClockOutAt)}`,
        confirmLabel: '되돌리기',
      });
    if (!ok) return;
    setError(null);
    setBusy(true);
    try {
      const result = await revertRecord(storeId, attendanceId);
      onReverted(result.voided ? '추가한 기록을 무효 처리했어요.' : '처음 찍은 시각으로 되돌렸어요.');
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="flex flex-col gap-5">
    {confirmDialog}
      <SheetHeader className="p-0">
        <SheetTitle>기록 이력</SheetTitle>
        <SheetDescription>{history ? history.memberName : '불러오는 중...'}</SheetDescription>
      </SheetHeader>
      <FormError message={error} />
      {history && (
        <>
          <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1.5 rounded-2xl bg-foreground/5 p-4 text-sm">
            <dt className="text-muted-foreground">처음 찍은 시각</dt>
            <dd data-testid="history-original" className="tabular-nums">
              {history.source === 'MANUAL' ? '없음 (나중에 추가한 기록)' : rangeLabel(history.originalClockInAt, history.originalClockOutAt)}
            </dd>
            <dt className="text-muted-foreground">반영된 시각</dt>
            <dd data-testid="history-current" className="tabular-nums font-medium">
              {history.voided ? '무효 처리됨' : rangeLabel(history.clockInAt, history.clockOutAt)}
            </dd>
          </dl>

          <ol className="flex flex-col gap-3">
            {history.histories.map((h, i) => (
              <li key={i} data-testid="history-entry" className="flex flex-col gap-0.5 border-l-2 border-violet-500/40 pl-3 text-sm">
                <span className="font-medium">
                  {ACTION_LABEL[h.action]}
                  <span className="ml-1.5 font-normal text-muted-foreground">{h.actorName} ({terms.role[h.actorRole]})</span>
                </span>
                <span className="tabular-nums text-xs text-muted-foreground">
                  {dateTimeLabel(h.occurredAt)} · {h.correctionMode === 'APPROVAL' ? '승인 후 반영' : '바로 반영'}
                </span>
                {(h.beforeClockInAt || h.afterClockInAt) && (
                  <span className="tabular-nums">
                    {rangeLabel(h.beforeClockInAt, h.beforeClockOutAt)} → {h.afterClockInAt ? rangeLabel(h.afterClockInAt, h.afterClockOutAt) : '없음'}
                  </span>
                )}
                {(h.reasonCode || h.reasonText) && <span className="text-xs text-muted-foreground">{reasonLabel(h.reasonCode, h.reasonText)}</span>}
              </li>
            ))}
            {history.histories.length === 0 && <li className="text-sm text-muted-foreground">수정 이력이 없어요.</li>}
          </ol>

          {canRevert && history.corrected && !history.voided && (
            <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => void revert()}>
              {busy ? '처리 중...' : history.source === 'MANUAL' ? '추가한 기록 무효 처리' : '처음 찍은 시각으로 되돌리기'}
            </button>
          )}
        </>
      )}
    </div>
  );
}
