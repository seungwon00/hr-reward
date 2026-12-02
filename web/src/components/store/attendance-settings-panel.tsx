import { useEffect, useState } from 'react';
import { changeAttendanceSettings, getAttendanceSettings } from '@/api/attendance';
import type { ErrorView } from '@/api/errorMessage';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const MAX_GRACE = 60;

// 지각·조퇴 허용 시간 설정 (OWNER만 보인다). 바꾼 값은 이후 출근 기록부터 적용된다
export function AttendanceSettingsPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [late, setLate] = useState<string | null>(null);
  const [earlyLeave, setEarlyLeave] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getAttendanceSettings(storeId)
      .then((s) => {
        if (ignore) return;
        setLate(String(s.lateGraceMinutes));
        setEarlyLeave(String(s.earlyLeaveGraceMinutes));
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const save = async () => {
    setError(null);
    setSaved(false);
    setBusy(true);
    try {
      const result = await changeAttendanceSettings(storeId, {
        lateGraceMinutes: Number(late), earlyLeaveGraceMinutes: Number(earlyLeave),
      });
      setLate(String(result.lateGraceMinutes));
      setEarlyLeave(String(result.earlyLeaveGraceMinutes));
      setSaved(true);
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Panel title="지각·조퇴 허용 시간">
      {late === null || earlyLeave === null ? (
        error ? <FormError message={error.message} details={error.details} /> : <p className="text-sm text-muted-foreground">불러오는 중...</p>
      ) : (
        <form className="flex flex-col gap-4" onSubmit={(e) => { e.preventDefault(); void save(); }}>
          <div className="flex flex-wrap items-end gap-4">
            <GraceField id="late-grace" label="지각 허용 (분)" value={late}
              onChange={(v) => { setLate(v); setSaved(false); }} />
            <GraceField id="early-leave-grace" label="조퇴 허용 (분)" value={earlyLeave}
              onChange={(v) => { setEarlyLeave(v); setSaved(false); }} />
            <button type="submit" disabled={busy} className={buttonStyles.primarySmall}>{busy ? '저장 중...' : '저장'}</button>
          </div>
          <p className="text-sm text-muted-foreground">
            일정 시작 + 지각 허용보다 늦게 출근하면 지각, 일정 종료 − 조퇴 허용보다 일찍 퇴근하면 조퇴예요.
            바꾼 값은 이후 출근부터 적용되고, 이미 출근한 기록의 판정은 바뀌지 않아요.
          </p>
          {saved && <p role="status" className="text-sm text-violet-600">저장했어요.</p>}
          <FormError message={error?.message} details={error?.details} />
        </form>
      )}
    </Panel>
  );
}

const GraceField = ({ id, label, value, onChange }: {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
}) => (
  <div className="flex flex-col gap-1">
    <label htmlFor={id} className="text-sm font-medium text-muted-foreground">{label}</label>
    <input id={id} type="number" min={0} max={MAX_GRACE} step={1} required value={value}
      onChange={(e) => onChange(e.target.value)}
      className="w-28 rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm tabular-nums focus:border-violet-400/70 focus:outline-none" />
  </div>
);
