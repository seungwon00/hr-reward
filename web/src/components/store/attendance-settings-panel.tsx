import { useEffect, useState } from 'react';
import { changeAttendanceSettings, getAttendanceSettings, type AttendanceSettings } from '@/api/attendance';
import type { ErrorView } from '@/api/errorMessage';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { NumberFieldError, NumberInput } from '@/components/ui/number-input';
import { useNumberField, type NumberField } from '@/lib/numberField';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const GRACE_RULE = { min: 0, max: 60, unit: '분' };

// 지각·조퇴 허용 시간 설정 (OWNER만 보인다). 바꾼 값은 이후 출근 기록부터 적용된다
export function AttendanceSettingsPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [settings, setSettings] = useState<AttendanceSettings | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getAttendanceSettings(storeId)
      .then((s) => !ignore && setSettings(s))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  return (
    <Panel title="지각·조퇴 허용 시간">
      {settings === null ? (
        error ? <FormError message={error.message} details={error.details} /> : <p className="text-sm text-muted-foreground">불러오는 중...</p>
      ) : (
        <SettingsForm storeId={storeId} initial={settings} />
      )}
    </Panel>
  );
}

// 입력칸 초기값이 불러온 설정이어야 해서 불러온 뒤에 그린다
function SettingsForm({ storeId, initial }: { storeId: number; initial: AttendanceSettings }) {
  const handleError = useApiErrorHandler();
  const late = useNumberField(initial.lateGraceMinutes, GRACE_RULE);
  const earlyLeave = useNumberField(initial.earlyLeaveGraceMinutes, GRACE_RULE);
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const invalid = late.value === null || earlyLeave.value === null || late.error !== null || earlyLeave.error !== null;

  const save = async () => {
    if (late.value === null || earlyLeave.value === null || invalid) return;
    setError(null);
    setSaved(false);
    setBusy(true);
    try {
      const result = await changeAttendanceSettings(storeId, {
        lateGraceMinutes: late.value, earlyLeaveGraceMinutes: earlyLeave.value,
      });
      late.set(result.lateGraceMinutes);
      earlyLeave.set(result.earlyLeaveGraceMinutes);
      setSaved(true);
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="flex flex-col gap-4" onSubmit={(e) => { e.preventDefault(); void save(); }}>
      <div className="flex flex-wrap items-start gap-4">
        <GraceField id="late-grace" label="지각 허용 (분)" field={late} onEdit={() => setSaved(false)} />
        <GraceField id="early-leave-grace" label="조퇴 허용 (분)" field={earlyLeave} onEdit={() => setSaved(false)} />
        <button type="submit" disabled={busy || invalid} className={`${buttonStyles.primarySmall} mt-6`}>{busy ? '저장 중...' : '저장'}</button>
      </div>
      <p className="text-sm text-muted-foreground">
        일정 시작 + 지각 허용보다 늦게 출근하면 지각, 일정 종료 − 조퇴 허용보다 일찍 퇴근하면 조퇴예요.
        바꾼 값은 이후 출근부터 적용되고, 이미 출근한 기록의 판정은 바뀌지 않아요.
      </p>
      {saved && <p role="status" className="text-sm text-violet-600">저장했어요.</p>}
      <FormError message={error?.message} details={error?.details} />
    </form>
  );
}

const GraceField = ({ id, label, field, onEdit }: {
  id: string;
  label: string;
  field: NumberField;
  onEdit: () => void;
}) => (
  <div className="flex flex-col gap-1">
    <label htmlFor={id} className="text-sm font-medium text-muted-foreground">{label}</label>
    <NumberInput id={id} field={field} onInput={onEdit}
      className="w-28 rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm tabular-nums focus:border-violet-400/70 focus:outline-none" />
    <NumberFieldError id={id} field={field} />
  </div>
);
