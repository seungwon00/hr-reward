import { useState } from 'react';
import { addRecord, correctRecord, type CorrectionReason, type WorkItem } from '@/api/attendance';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from '@/components/ui/sheet';
import { seoulNow } from '@/lib/attendance';
import {
  addDefaults, correctionFormError, fromInputValue, rangeLabel, REASON_OPTIONS, resultMessage, reviewedNotice,
  toInputValue,
} from '@/lib/correction';
import { dayLabel, shiftLabel } from '@/lib/schedule';
import { useCorrectionErrorHandler } from '@/components/attendance/use-correction-error';

/**
 * 고칠 대상: 기존 기록 수정, 또는 기록 추가(일정에 연결하거나 일정 외 근무).
 * memberId를 주면 관리자가 그 직원 기록을 대신 추가한다 (없으면 본인)
 */
export type CorrectionTarget =
  | { kind: 'edit'; item: WorkItem }
  | { kind: 'add'; date: string; item?: WorkItem; memberId?: number; memberName?: string };

const inputClass =
  'w-full rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm tabular-nums focus:border-violet-400/70 focus:outline-none';

/**
 * 기록 수정·추가 시트. 저장하면 바로 반영되거나(사장님·매니저가 다른 직원 기록, 바로 반영 매장)
 * 승인 요청이 된다(승인 후 반영 매장, 사장님이 확인한 기록). 결과 문구를 onSaved로 넘긴다.
 * own: 본인 기록인지 (사장님이 확인한 기록 안내에 쓴다)
 */
export function CorrectionSheet({ storeId, target, own, onClose, onSaved }: {
  storeId: number;
  target: CorrectionTarget | null;
  own: boolean;
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  return (
    <Sheet open={target !== null} onOpenChange={(open) => !open && onClose()}>
      <SheetContent side="right" className="w-full overflow-y-auto p-6 sm:max-w-md">
        {target && (
          // 대상이 바뀌면 입력값을 새로 채운다
          <CorrectionForm key={formKey(target)} storeId={storeId} target={target} own={own} onSaved={onSaved} />
        )}
      </SheetContent>
    </Sheet>
  );
}

const formKey = (t: CorrectionTarget) =>
  t.kind === 'edit' ? `edit-${t.item.attendanceId}` : `add-${t.date}-${t.item?.scheduleId ?? 'u'}-${t.memberId ?? 'me'}`;

function CorrectionForm({ storeId, target, own, onSaved }: {
  storeId: number;
  target: CorrectionTarget;
  own: boolean;
  onSaved: (message: string) => void;
}) {
  const handleError = useCorrectionErrorHandler();
  const initial = target.kind === 'edit'
    ? { clockIn: toInputValue(target.item.clockInAt), clockOut: toInputValue(target.item.clockOutAt) }
    : addDefaults(target.date, target.item);
  const [clockIn, setClockIn] = useState(initial.clockIn);
  const [clockOut, setClockOut] = useState(initial.clockOut);
  const [reason, setReason] = useState<CorrectionReason | null>(null);
  const [memo, setMemo] = useState('');
  const [touched, setTouched] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const formError = correctionFormError(clockIn, clockOut, seoulNow());

  const item = target.item;
  const notice = target.kind === 'edit' ? reviewedNotice(target.item, own) : null;

  const save = async () => {
    setTouched(true);
    if (formError) return;
    setError(null);
    setBusy(true);
    const input = {
      clockInAt: fromInputValue(clockIn),
      clockOutAt: fromInputValue(clockOut),
      reasonCode: reason,
      reasonText: memo.trim() === '' ? null : memo.trim(),
    };
    try {
      const result = target.kind === 'edit'
        ? await correctRecord(storeId, target.item.attendanceId!, input)
        : await addRecord(storeId, {
          ...input,
          ...(target.memberId !== undefined && { memberId: target.memberId }),
          ...(target.item?.scheduleId != null && { scheduleId: target.item.scheduleId }),
        });
      onSaved(resultMessage(result));
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="flex flex-col gap-5" onSubmit={(e) => { e.preventDefault(); void save(); }}>
      <SheetHeader className="p-0">
        <SheetTitle>{target.kind === 'edit' ? '기록 수정' : '기록 추가'}</SheetTitle>
        <SheetDescription>
          {target.kind === 'edit' ? dayLabel((item?.scheduledStartAt ?? item?.clockInAt ?? '').slice(0, 10)) : dayLabel(target.date)}
          {target.kind === 'add' && target.memberName && ` · ${target.memberName}`}
          {target.kind === 'edit' && item && item.memberName && ` · ${item.memberName}`}
          {' · '}
          {item?.scheduledStartAt && item.scheduledEndAt ? `일정 ${shiftLabel(item.scheduledStartAt, item.scheduledEndAt)}` : '일정 외 근무'}
        </SheetDescription>
      </SheetHeader>

      {target.kind === 'edit' && target.item.corrected && target.item.source === 'PUNCH' && (
        <p className="rounded-2xl bg-foreground/5 px-3 py-2 text-xs text-muted-foreground">
          처음 찍은 시각 {rangeLabel(target.item.originalClockInAt, target.item.originalClockOutAt)}
        </p>
      )}
      {notice && (
        <p data-testid="reviewed-notice" className="rounded-2xl bg-amber-500/10 px-3 py-2 text-sm text-amber-800 dark:text-amber-300">
          {notice}
        </p>
      )}

      <div className="grid gap-3">
        <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
          출근
          <input type="datetime-local" required value={clockIn} onChange={(e) => setClockIn(e.target.value)} className={inputClass} />
        </label>
        <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
          퇴근
          <input type="datetime-local" required value={clockOut} onChange={(e) => setClockOut(e.target.value)} className={inputClass} />
        </label>
        {touched && formError && <p role="alert" className="text-sm text-destructive">{formError}</p>}
      </div>

      <fieldset className="flex flex-col gap-2">
        <legend className="mb-2 text-sm font-medium text-muted-foreground">사유 (선택)</legend>
        <div className="flex flex-wrap gap-2">
          {REASON_OPTIONS.map((o) => (
            <button key={o.code} type="button" aria-pressed={reason === o.code}
              onClick={() => setReason(reason === o.code ? null : o.code)}
              className={`rounded-full border px-3 py-1.5 text-sm transition-colors ${
                reason === o.code
                  ? 'border-violet-500 bg-violet-500/10 font-medium text-violet-700 dark:text-violet-300'
                  : 'border-border hover:bg-foreground/5'
              }`}>
              {o.label}
            </button>
          ))}
        </div>
        <input type="text" maxLength={200} placeholder="메모 (선택)" value={memo} onChange={(e) => setMemo(e.target.value)}
          aria-label="메모" className={inputClass} />
      </fieldset>

      <FormError message={error} />
      <button type="submit" disabled={busy} className={buttonStyles.primary}>{busy ? '저장 중...' : '저장'}</button>
    </form>
  );
}
