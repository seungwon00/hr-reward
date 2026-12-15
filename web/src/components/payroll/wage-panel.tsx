import { useCallback, useEffect, useState } from 'react';
import { Lock, Trash2 } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import {
  changePayProfile, createHourlyWage, deleteHourlyWage, getHourlyWages, getPayProfile,
  type DayOfWeek, type DeductionType, type HourlyWage, type PayProfile,
} from '@/api/payroll';
import { getMembers, type StoreMember } from '@/api/store';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { DAYS_OF_WEEK, DAY_OF_WEEK_LABEL, DEDUCTION_LABEL, NOTES, dateLabel, deductionNote, wonLabel } from '@/lib/payroll';
import { addDays, seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { josa } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

const INPUT = 'rounded-xl border border-border bg-background px-3 py-2 text-sm';

/** 시급 설정: 매장 기본 시급 이력 + 직원별 개별 시급·공제 방식·주휴일 */
export function WagePanel({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  return (
    <div className="flex flex-col gap-8">
      <section className="flex flex-col gap-3">
        <h3 className="font-semibold">{terms.org} 기본 시급</h3>
        <p className="text-sm text-muted-foreground">개별 시급을 정하지 않은 {terms.member}에게 적용돼요. 바꾸면 적용 시작일 0시부터 새 시급으로 계산해요.</p>
        <WageHistory storeId={storeId} memberId={null} />
      </section>
      <MemberSettings storeId={storeId} />
    </div>
  );
}

/**
 * 시급 이력 (최신 적용일 먼저)과 추가 폼. memberId가 null이면 매장 기본, 아니면 그 직원 개별 시급
 * (직원 행은 금액을 비우면 그날부터 매장 기본을 따른다). 마감된 기간에 영향을 주는 행은 자물쇠로 막는다
 */
export function WageHistory({ storeId, memberId }: { storeId: number; memberId: number | null }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [wages, setWages] = useState<HourlyWage[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [amount, setAmount] = useState('');
  const [from, setFrom] = useState(() => addDays(seoulToday(), 1));
  const [busy, setBusy] = useState(false);
  const [confirm, confirmDialog] = useConfirm();

  const load = useCallback(() => getHourlyWages(storeId, memberId ?? undefined)
    .then(setWages)
    .catch((e: unknown) => setError(handleError(e))), [handleError, storeId, memberId]);

  // 직원을 바꾸면 부모가 key로 새로 그리므로 처음 불러올 때만 "불러오는 중"
  useEffect(() => {
    void load();
  }, [load]);

  const add = async () => {
    const wage = amount.trim() === '' ? null : Number(amount);
    if (memberId === null && wage === null) {
      setError({ message: `${terms.org} 기본 시급을 입력해 주세요.`, details: [] });
      return;
    }
    setError(null);
    setBusy(true);
    try {
      await createHourlyWage(storeId, { memberId, hourlyWage: wage, effectiveFrom: from });
      setAmount('');
      await load();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const remove = async (w: HourlyWage) => {
    if (!(await confirm({
      title: `${dateLabel(w.effectiveFrom)}부터 적용되는 시급을 지울까요?`,
      description: '지우면 그 전 시급이 계속 적용돼요.',
      confirmLabel: '지우기',
      danger: true,
    }))) return;
    setError(null);
    try {
      await deleteHourlyWage(storeId, w.wageId);
      await load();
    } catch (e) {
      setError(handleError(e));
    }
  };

  return (
    <div className="flex flex-col gap-3">
      {confirmDialog}
      <FormError message={error?.message} details={error?.details} />
      <form className="flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); void add(); }}>
        <label className="flex flex-col gap-1 text-sm">
          <span>{memberId === null ? '시급 (원)' : `개별 시급 (원, 비우면 ${terms.org} 기본)`}</span>
          <input type="number" min={1} max={1000000} inputMode="numeric" value={amount}
            onChange={(e) => setAmount(e.target.value)} className={`${INPUT} w-40`} aria-label="시급" />
        </label>
        <label className="flex flex-col gap-1 text-sm">
          <span>적용 시작일</span>
          <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} className={INPUT} aria-label="적용 시작일" required />
        </label>
        <button type="submit" disabled={busy} className={buttonStyles.primarySmall}>{busy ? '저장 중...' : '추가'}</button>
      </form>

      {wages === null ? (
        <p className="text-sm text-muted-foreground">불러오는 중...</p>
      ) : (
        <WageRows wages={wages} onDelete={(w) => void remove(w)} />
      )}
    </div>
  );
}

/** 이력 행 (테스트용으로 분리) */
export function WageRows({ wages, onDelete }: { wages: HourlyWage[]; onDelete: (w: HourlyWage) => void }) {
  const terms = useOrgTerms();
  if (wages.length === 0) return <p className="text-sm text-muted-foreground">아직 정한 시급이 없어요.</p>;
  return (
    <ul className="divide-y divide-border">
      {wages.map((w) => (
        <li key={w.wageId} data-testid="wage-row" className="flex flex-wrap items-center gap-3 py-2 text-sm">
          <span className="w-36 tabular-nums">{dateLabel(w.effectiveFrom)}부터</span>
          <span className="font-semibold tabular-nums">{w.hourlyWage === null ? `${terms.org} 기본 따름` : wonLabel(w.hourlyWage)}</span>
          {w.belowMinimumWage && w.minimumWage !== null && (
            <span data-testid="below-minimum" className="rounded-full bg-destructive/10 px-2 py-0.5 text-xs font-medium text-destructive">
              {w.effectiveFrom.slice(0, 4)}년 최저임금 {wonLabel(w.minimumWage)}보다 낮아요
            </span>
          )}
          <span className="text-xs text-muted-foreground">{w.createdByName}</span>
          <span className="ml-auto">
            {w.editable ? (
              <button type="button" aria-label="시급 지우기" className="rounded-lg p-1.5 text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                onClick={() => onDelete(w)}>
                <Trash2 className="h-4 w-4" />
              </button>
            ) : (
              <span title="마감된 기간에 적용되는 시급이라 바꿀 수 없어요" className="flex items-center gap-1 text-xs text-muted-foreground">
                <Lock className="h-3.5 w-3.5" /> 마감됨
              </span>
            )}
          </span>
        </li>
      ))}
    </ul>
  );
}

/** 직원을 골라 개별 시급·공제 방식·주휴일을 정한다 */
function MemberSettings({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [members, setMembers] = useState<StoreMember[] | null>(null);
  const [memberId, setMemberId] = useState<number | null>(null);

  useEffect(() => {
    let ignore = false;
    getMembers(storeId, 'ACTIVE')
      .then((m) => {
        if (ignore) return;
        setMembers(m);
        setMemberId((current) => current ?? m[0]?.memberId ?? null);
      })
      .catch((e: unknown) => !ignore && handleError(e));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  return (
    <section className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center gap-3">
        <h3 className="font-semibold">{terms.member}별 설정</h3>
        {members && members.length > 0 && (
          <select aria-label={terms.member} value={memberId ?? ''} onChange={(e) => setMemberId(Number(e.target.value))} className={INPUT}>
            {members.map((m) => <option key={m.memberId} value={m.memberId}>{m.name}</option>)}
          </select>
        )}
      </div>
      {members?.length === 0 && <p className="text-sm text-muted-foreground">{josa(terms.member, '이')} 없어요.</p>}
      {memberId !== null && (
        <div key={memberId} className="flex flex-col gap-5">
          <ProfileForm storeId={storeId} memberId={memberId} />
          <div className="flex flex-col gap-2">
            <h4 className="text-sm font-medium">개별 시급</h4>
            <WageHistory storeId={storeId} memberId={memberId} />
          </div>
        </div>
      )}
    </section>
  );
}

const DEDUCTIONS: DeductionType[] = ['NONE', 'BUSINESS_INCOME', 'SOCIAL_INSURANCE'];

/** 공제 방식·주휴일 (저장 버튼). 3.3%·4대보험을 고르면 안내 문구 */
export function ProfileForm({ storeId, memberId }: { storeId: number; memberId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [profile, setProfile] = useState<PayProfile | null>(null);
  const [deduction, setDeduction] = useState<DeductionType>('NONE');
  const [holiday, setHoliday] = useState<DayOfWeek | ''>('');
  const [status, setStatus] = useState<{ saved: boolean; error: ErrorView | null }>({ saved: false, error: null });

  useEffect(() => {
    let ignore = false;
    getPayProfile(storeId, memberId)
      .then((p) => {
        if (ignore) return;
        setProfile(p);
        setDeduction(p.deductionType);
        setHoliday(p.weeklyHoliday ?? '');
      })
      .catch((e: unknown) => !ignore && setStatus({ saved: false, error: handleError(e) }));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, memberId]);

  const save = async () => {
    try {
      const p = await changePayProfile(storeId, memberId, { deductionType: deduction, weeklyHoliday: holiday === '' ? null : holiday });
      setProfile(p);
      setStatus({ saved: true, error: null });
    } catch (e) {
      setStatus({ saved: false, error: handleError(e) });
    }
  };

  if (!profile) return <FormError message={status.error?.message} details={status.error?.details} />;
  const note = deductionNote(deduction);
  return (
    <form className="flex flex-col gap-3" onSubmit={(e) => { e.preventDefault(); void save(); }}>
      <fieldset className="flex flex-col gap-1.5">
        <legend className="mb-1 text-sm font-medium">공제 방식</legend>
        {/* id·htmlFor로 연결해 글자를 눌러도 고르고, 화면 읽기 프로그램이 화면 문구로 읽는다 */}
        {DEDUCTIONS.map((d) => (
          <div key={d} className="flex items-center gap-2 text-sm">
            <input type="radio" id={`deduction-${memberId}-${d}`} name={`deduction-${memberId}`} value={d}
              checked={deduction === d} onChange={() => { setDeduction(d); setStatus({ saved: false, error: null }); }} />
            <label htmlFor={`deduction-${memberId}-${d}`} className="cursor-pointer">{DEDUCTION_LABEL[d]}</label>
          </div>
        ))}
        {note && <p data-testid="deduction-note" className="text-xs text-muted-foreground">{note}</p>}
      </fieldset>
      <label className="flex flex-wrap items-center gap-2 text-sm">
        <span className="font-medium">주휴일</span>
        <select aria-label="주휴일" value={holiday} onChange={(e) => { setHoliday(e.target.value as DayOfWeek | ''); setStatus({ saved: false, error: null }); }}
          className={INPUT}>
          <option value="">지정 안 함</option>
          {DAYS_OF_WEEK.map((d) => <option key={d} value={d}>{DAY_OF_WEEK_LABEL[d]}</option>)}
        </select>
        <span className="text-xs text-muted-foreground">5인 이상 {terms.org}에서 주휴일에 일하면 휴일근로 가산을 붙여요.</span>
      </label>
      <p className="text-xs text-muted-foreground">{NOTES.weekly15Hours}</p>
      <div className="flex items-center gap-3">
        <button type="submit" className={buttonStyles.primarySmall}>저장</button>
        {status.saved && <span role="status" className="text-sm text-violet-600">저장했어요.</span>}
      </div>
      <FormError message={status.error?.message} details={status.error?.details} />
    </form>
  );
}
