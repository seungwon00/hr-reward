import { useEffect, useState } from 'react';
import { getAcademySettings, saveAcademySettings, type AcademySettings } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { StatusNotice } from '@/components/ui/status-notice';
import { buttonStyles } from '@/components/ui/button-styles';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 학원 설정 (원장): PIN 길이, 학생 지각·조퇴 허용 시간, 태블릿 포인트 표시, 퇴원 후 보관 기간
export function AcademySettingsPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [saved, setSaved] = useState<AcademySettings | null>(null);
  const [form, setForm] = useState<AcademySettings | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getAcademySettings(storeId)
      .then((s) => {
        if (ignore) return;
        setSaved(s);
        setForm(s);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  if (!form || !saved) {
    return (
      <Section title="학원 설정">
        {error ? <FormError message={error.message} details={error.details} /> : <LoadingBlock lines={4} />}
      </Section>
    );
  }

  const save = async () => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const { activeStudentCount: _count, recommendSixDigitPin: _recommend, ...input } = form;
      const result = await saveAcademySettings(storeId, input);
      setSaved(result);
      setForm(result);
      setNotice('저장했어요.');
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const num = (key: 'studentLateGraceMinutes' | 'studentEarlyLeaveGraceMinutes' | 'retentionDaysAfterLeave', value: string) =>
    setForm({ ...form, [key]: value === '' ? 0 : Number(value) });

  return (
    <Section title="학원 설정">
        <div className="flex flex-col gap-4">
          {notice && <StatusNotice key={notice}>{notice}</StatusNotice>}
          <FormError message={error?.message} details={error?.details} />
          {saved.recommendSixDigitPin && (
            <p role="status" className="rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
              수강 중인 학생이 {saved.activeStudentCount}명이에요. <strong className="font-medium">6자리 PIN을 권해요</strong>.
            </p>
          )}
          <fieldset className="flex flex-col gap-2">
            <legend className="mb-1 text-sm font-medium text-muted-foreground">출석 PIN 길이</legend>
            <div className="flex gap-2">
              {([4, 6] as const).map((n) => (
                <label key={n} htmlFor={`pin-length-${n}`} className="flex cursor-pointer items-center gap-2 rounded-2xl border border-border px-3 py-1.5 text-sm">
                  <input id={`pin-length-${n}`} type="radio" name="pin-length" checked={form.pinLength === n}
                    onChange={() => setForm({ ...form, pinLength: n })} className="accent-violet-600" />
                  {n}자리
                </label>
              ))}
            </div>
            <p className="text-xs text-muted-foreground">바꾸면 새로 발급하는 PIN부터 적용돼요. 기존 학생은 PIN을 재발급하세요.</p>
          </fieldset>
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="academy-late-grace">학생 지각 허용 (분)</label>
              <input id="academy-late-grace" type="number" min={0} max={30} value={form.studentLateGraceMinutes}
                onChange={(e) => num('studentLateGraceMinutes', e.target.value)} className={`${INPUT} text-foreground`} />
            </div>
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="academy-early-leave-grace">학생 조퇴 허용 (분)</label>
              <input id="academy-early-leave-grace" type="number" min={0} max={30} value={form.studentEarlyLeaveGraceMinutes}
                onChange={(e) => num('studentEarlyLeaveGraceMinutes', e.target.value)} className={`${INPUT} text-foreground`} />
            </div>
            <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              <label htmlFor="academy-retention-days">퇴원 후 보관 (일)</label>
              <input id="academy-retention-days" type="number" min={30} max={1825} value={form.retentionDaysAfterLeave}
                onChange={(e) => num('retentionDaysAfterLeave', e.target.value)} className={`${INPUT} text-foreground`} />
            </div>
          </div>
          <label htmlFor="kiosk-show-points" className="flex cursor-pointer items-center gap-2 text-sm">
            <input id="kiosk-show-points" type="checkbox" checked={form.kioskShowPoints}
              onChange={(e) => setForm({ ...form, kioskShowPoints: e.target.checked })} className="accent-violet-600" />
            태블릿 출석 화면에 포인트 보여 주기
          </label>
          <p className="text-xs text-muted-foreground">퇴원 후 보관 기간은 보호자 동의서에 그대로 적혀요. 바꾸면 동의서를 다시 받아 주세요.</p>
          <div className="flex justify-end">
            <button type="button" disabled={busy} className={buttonStyles.primarySmall} onClick={() => void save()}>
              저장
            </button>
          </div>
        </div>
    </Section>
  );
}
