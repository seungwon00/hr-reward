import { useEffect, useState } from 'react';
import type { ErrorView } from '@/api/errorMessage';
import { changePaySettings, getPaySettings, type PaySettings, type WorkforceSize } from '@/api/payroll';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { payDayLabel } from '@/lib/payroll';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { josa } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

const SIZES: { value: WorkforceSize; label: string; description: string }[] = [
  {
    value: 'UNDER_FIVE', label: '5인 미만',
    description: '연장·야간·휴일근로 가산(50%)을 붙이지 않아요 (근로기준법 제11조, 시행령 별표 1). 주휴수당은 같아요.',
  },
  {
    value: 'FIVE_OR_MORE', label: '5인 이상',
    description: '연장·야간·휴일근로에 50% 가산을 붙여요 (근로기준법 제56조).',
  },
];

const INPUT = 'rounded-xl border border-border bg-background px-3 py-2 text-sm';

/** 매장 급여 설정 (OWNER): 상시 근로자 5인 이상 여부, 직원에게 예상 급여 보여 주기, 임금 지급일 */
export function PaySettingsPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [settings, setSettings] = useState<PaySettings | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getPaySettings(storeId)
      .then((s) => !ignore && setSettings(s))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  // 마감 화면·인건비 표의 "설정으로 가기"(#pay-settings)로 왔으면 불러온 뒤 이 패널로 내린다
  useEffect(() => {
    if (settings && window.location.hash === '#pay-settings') {
      document.getElementById('pay-settings')?.scrollIntoView?.({ block: 'start' });
    }
  }, [settings]);

  return (
    // #pay-settings 바로가기 대상은 설정 화면의 섹션 틀(id)이 맡는다 (id가 두 번 생기지 않게)
    <Section title="급여 설정">
      {settings === null
        ? (error ? <FormError message={error.message} details={error.details} /> : <LoadingBlock lines={2} />)
        : <PaySettingsForm storeId={storeId} initial={settings} />}
    </Section>
  );
}

/** 폼 본문 (테스트용으로 분리). 매장 규모를 골라야 저장할 수 있다 */
export function PaySettingsForm({ storeId, initial }: { storeId: number; initial: PaySettings }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [size, setSize] = useState<WorkforceSize | null>(initial.workforceSize);
  const [visible, setVisible] = useState(initial.payrollVisibleToEmployees);
  const [payDay, setPayDay] = useState(initial.payDay);
  const [offset, setOffset] = useState(initial.payMonthOffset);
  const [busy, setBusy] = useState(false);
  const [status, setStatus] = useState<{ saved: boolean; error: ErrorView | null }>({ saved: false, error: null });
  const edit = () => setStatus({ saved: false, error: null });

  const save = async () => {
    if (!size) return;
    setBusy(true);
    try {
      const result = await changePaySettings(storeId, {
        workforceSize: size, payrollVisibleToEmployees: visible, payDay, payMonthOffset: offset,
      });
      setSize(result.workforceSize);
      setStatus({ saved: true, error: null });
    } catch (e) {
      setStatus({ saved: false, error: handleError(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="flex flex-col gap-5" onSubmit={(e) => { e.preventDefault(); void save(); }}>
      <fieldset className="flex flex-col gap-2">
        <legend className="mb-1 font-medium">상시 근로자 수</legend>
        {size === null && (
          <p role="alert" className="text-sm text-amber-700 dark:text-amber-400">
            아직 고르지 않았어요. 시급을 쓰는 {josa(terms.org, '은')} 골라야 근태 마감(급여 확정)을 할 수 있어요.
          </p>
        )}
        {/* 이름은 label(htmlFor), 설명은 aria-describedby로 따로 읽힌다 */}
        {SIZES.map((s) => (
          <div key={s.value} className="flex items-start gap-2 text-sm">
            <input type="radio" id={`workforce-${s.value}`} name="workforce-size" value={s.value} checked={size === s.value}
              aria-describedby={`workforce-${s.value}-desc`} className="mt-1" onChange={() => { setSize(s.value); edit(); }} />
            <div>
              <label htmlFor={`workforce-${s.value}`} className="cursor-pointer font-medium">{s.label}</label>
              <p id={`workforce-${s.value}-desc`} className="text-muted-foreground">{s.description}</p>
            </div>
          </div>
        ))}
      </fieldset>

      <div className="flex items-start gap-2 text-sm">
        <input id="payroll-visible" type="checkbox" checked={visible} aria-describedby="payroll-visible-desc" className="mt-1"
          onChange={(e) => { setVisible(e.target.checked); edit(); }} />
        <div>
          <label htmlFor="payroll-visible" className="cursor-pointer font-medium">{terms.member}에게 이번 달 예상 급여 보여 주기</label>
          <p id="payroll-visible-desc" className="text-muted-foreground">꺼도 마감 후 확정된 임금명세서는 {terms.member}에게 보여요 (법정 교부).</p>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 text-sm">
        <span className="font-medium">임금 지급일</span>
        <select aria-label="지급 달" value={offset} onChange={(e) => { setOffset(Number(e.target.value)); edit(); }} className={INPUT}>
          <option value={1}>다음 달</option>
          <option value={0}>그 달</option>
        </select>
        <select aria-label="지급일" value={payDay} onChange={(e) => { setPayDay(Number(e.target.value)); edit(); }} className={INPUT}>
          {Array.from({ length: 31 }, (_, i) => i + 1).map((d) => (
            <option key={d} value={d}>{d === 31 ? '말일' : `${d}일`}</option>
          ))}
        </select>
        <span data-testid="pay-day-label" className="text-muted-foreground">({payDayLabel({ payDay, payMonthOffset: offset })} 지급, 명세서에 적혀요)</span>
      </div>

      <div className="flex items-center gap-3">
        <button type="submit" disabled={busy || size === null} className={buttonStyles.primarySmall}>{busy ? '저장 중...' : '저장'}</button>
        {status.saved && <span role="status" className="text-sm text-violet-600">저장했어요.</span>}
      </div>
      <FormError message={status.error?.message} details={status.error?.details} />
    </form>
  );
}
