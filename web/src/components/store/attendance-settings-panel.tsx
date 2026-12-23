import { useEffect, useState } from 'react';
import {
  changeAttendanceSettings, getAttendanceSettings, type AttendanceSettings, type CorrectionMode,
} from '@/api/attendance';
import type { ErrorView } from '@/api/errorMessage';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { NumberFieldError, NumberInput } from '@/components/ui/number-input';
import { displayedMode, graceSaveBody, hasUnsavedGrace, modeChangeBody } from '@/lib/attendanceSettings';
import { useNumberField, type NumberField } from '@/lib/numberField';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { josa, type OrgTerms } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

const GRACE_RULE = { min: 0, max: 60, unit: '분' };

const modesFor = (terms: OrgTerms): { value: CorrectionMode; label: string; description: string }[] => [
  { value: 'IMMEDIATE', label: '바로 반영', description: `${josa(terms.member, '이')} 고치면 바로 반영돼요. 월 마감 때 수정한 기록을 확인할 수 있어요.` },
  { value: 'APPROVAL', label: '승인 후 반영', description: `${josa(terms.member, '이')} 고치면 승인 대기로 남고, ${terms.owner}이나 ${josa(terms.manager, '이')} 승인해야 반영돼요.` },
];

// 근태 설정 (OWNER만 보인다): 지각·조퇴 허용 시간(이후 출근 기록부터 적용)과 출퇴근 기록 수정 방식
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
    <Section title="근태 설정">
      {settings === null ? (
        error ? <FormError message={error.message} details={error.details} /> : <LoadingBlock lines={2} />
      ) : (
        <SettingsForm storeId={storeId} initial={settings} />
      )}
    </Section>
  );
}

/**
 * 입력칸 초기값이 불러온 설정이어야 해서 불러온 뒤에 그린다.
 * - 지각·조퇴 허용 시간: 저장 버튼으로 저장. 저장된 값과 다르면 "저장하지 않은 변경이 있어요"
 * - 수정 방식: 누르는 즉시 저장. 저장 중에는 라디오를 잠그고, 실패하면 원래 값으로 되돌린다
 * 두 저장이 서로의 값을 덮어쓰지 않게 저장 중에는 둘 다 잠근다
 */
function SettingsForm({ storeId, initial }: { storeId: number; initial: AttendanceSettings }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const late = useNumberField(initial.lateGraceMinutes, GRACE_RULE);
  const earlyLeave = useNumberField(initial.earlyLeaveGraceMinutes, GRACE_RULE);
  const [saved, setSaved] = useState<AttendanceSettings>(initial);
  const [pendingMode, setPendingMode] = useState<CorrectionMode | null>(null);
  const [busy, setBusy] = useState<'grace' | 'mode' | null>(null);
  const [graceStatus, setGraceStatus] = useState<Status>(null);
  const [modeStatus, setModeStatus] = useState<Status>(null);
  const invalid = late.value === null || earlyLeave.value === null || late.error !== null || earlyLeave.error !== null;
  const dirty = hasUnsavedGrace(saved, late.value, earlyLeave.value);
  const mode = displayedMode(saved, pendingMode);

  const saveGrace = async () => {
    if (late.value === null || earlyLeave.value === null || invalid || busy) return;
    setGraceStatus(null);
    setBusy('grace');
    try {
      const result = await changeAttendanceSettings(storeId, graceSaveBody(saved, late.value, earlyLeave.value));
      setSaved(result);
      late.set(result.lateGraceMinutes);
      earlyLeave.set(result.earlyLeaveGraceMinutes);
      setGraceStatus({ kind: 'saved' });
    } catch (e) {
      const view = handleError(e);
      if (view) setGraceStatus({ kind: 'error', view });
    } finally {
      setBusy(null);
    }
  };

  const changeMode = async (next: CorrectionMode) => {
    if (busy || next === saved.correctionMode) return;
    setModeStatus(null);
    setPendingMode(next);
    setBusy('mode');
    try {
      const result = await changeAttendanceSettings(storeId, modeChangeBody(saved, next));
      // 입력 중인 허용 시간 칸은 건드리지 않고 저장된 값만 바꾼다
      setSaved(result);
      setModeStatus({ kind: 'saved' });
    } catch (e) {
      const view = handleError(e);
      if (view) setModeStatus({ kind: 'error', view });
    } finally {
      // 성공이면 저장된 값이, 실패면 원래 값이 보인다
      setPendingMode(null);
      setBusy(null);
    }
  };

  return (
    <div className="flex flex-col gap-6">
      <form className="flex flex-col gap-3" onSubmit={(e) => { e.preventDefault(); void saveGrace(); }}>
        <div className="flex flex-wrap items-start gap-4">
          <GraceField id="late-grace" label="지각 허용 (분)" field={late} onEdit={() => setGraceStatus(null)} />
          <GraceField id="early-leave-grace" label="조퇴 허용 (분)" field={earlyLeave} onEdit={() => setGraceStatus(null)} />
          <button type="submit" disabled={busy !== null || invalid || !dirty} className={`${buttonStyles.primarySmall} mt-6`}>
            {busy === 'grace' ? '저장 중...' : '저장'}
          </button>
        </div>
        {dirty && busy !== 'grace' && (
          <p data-testid="grace-unsaved" className="text-sm text-amber-700 dark:text-amber-400">저장하지 않은 변경이 있어요.</p>
        )}
        <StatusLine status={graceStatus} />
        <p className="text-sm text-muted-foreground">
          일정 시작 + 지각 허용보다 늦게 출근하면 지각, 일정 종료 − 조퇴 허용보다 일찍 퇴근하면 조퇴예요.
          바꾼 값은 이후 출근부터 적용되고, 이미 출근한 기록의 판정은 바뀌지 않아요.
        </p>
      </form>

      <fieldset disabled={busy !== null} aria-busy={busy === 'mode'} className="flex flex-col gap-2">
        <legend className="mb-1 text-sm font-medium text-muted-foreground">
          {josa(terms.member, '이')} 자기 출퇴근 기록을 고칠 때 <span className="font-normal">· 누르면 바로 저장돼요</span>
        </legend>
        {/* 카드 어디를 눌러도 고르도록 label이 감싸고(htmlFor), 이름은 제목만(aria-labelledby), 설명은 aria-describedby */}
        {modesFor(terms).map((m) => (
          <label key={m.value} htmlFor={`correction-mode-${m.value}`} className={`flex items-start gap-3 rounded-2xl border p-3 text-sm transition-colors ${
            mode === m.value ? 'border-violet-500 bg-violet-500/5' : 'border-border hover:bg-foreground/5'
          } ${busy !== null ? 'cursor-wait opacity-70' : 'cursor-pointer'}`}>
            <input type="radio" id={`correction-mode-${m.value}`} name="correction-mode" value={m.value} checked={mode === m.value}
              aria-labelledby={`correction-mode-${m.value}-name`} aria-describedby={`correction-mode-${m.value}-desc`}
              onChange={() => void changeMode(m.value)} className="mt-0.5 accent-violet-600" />
            <span className="flex flex-col gap-0.5">
              <span id={`correction-mode-${m.value}-name`} className="font-medium">{m.label}</span>
              <span id={`correction-mode-${m.value}-desc`} className="text-muted-foreground">{m.description}</span>
            </span>
          </label>
        ))}
        {busy === 'mode' && <p role="status" className="text-sm text-muted-foreground">저장 중...</p>}
        <StatusLine status={modeStatus} />
        <p className="text-xs text-muted-foreground">
          바꿔도 이미 들어온 승인 대기 요청은 그대로 승인·거절할 수 있어요. {terms.owner}·{josa(terms.manager, '이')} 고친 기록을 {josa(terms.member, '이')} 다시 고치면 설정과 관계없이 승인이 필요해요.
        </p>
      </fieldset>
    </div>
  );
}

type Status = { kind: 'saved' } | { kind: 'error'; view: ErrorView } | null;

const StatusLine = ({ status }: { status: Status }) => {
  if (status === null) return null;
  if (status.kind === 'saved') return <p role="status" className="text-sm text-violet-600">저장했어요.</p>;
  return <FormError message={status.view.message} details={status.view.details} />;
};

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
