import { useEffect, useState } from 'react';
import { AlertTriangle, ChevronDown, Gift } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import { approveRewards, getClosingRewards, setRewardCandidateExcluded, type ClosingRewards } from '@/api/reward';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { monthLabel } from '@/lib/calendar';
import { conditionLabel, couponLabel } from '@/lib/reward';
import { hoursLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { josa } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

/**
 * 마감된 달의 보상 검토: "보상 대상 N명 · 검토하기" → 규칙별 대상자(체크 해제 = 제외) → 사장님이 전체 승인.
 * 대상자는 마감 스냅샷으로 계산됐고, 승인하면 쿠폰이 지급된다 (지급된 마감은 취소할 수 없다).
 * onChanged: 승인 후 마감 정보(취소 가능 여부)를 다시 불러오게 알린다
 */
export function RewardReview({ storeId, month, isOwner, onChanged }: {
  storeId: number;
  month: string;
  isOwner: boolean;
  onChanged: () => void;
}) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [rewards, setRewards] = useState<ClosingRewards | null>(null);
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getClosingRewards(storeId, month)
      .then((r) => !ignore && setRewards(r))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, month]);

  const run = async (action: () => Promise<ClosingRewards>, after?: () => void) => {
    setError(null);
    setBusy(true);
    try {
      setRewards(await action());
      after?.();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  if (!rewards) return <FormError message={error?.message} details={error?.details} />;

  const { pending, approved, excluded } = rewards.counts;
  const total = pending + approved + excluded;
  // 같은 직원이 여러 규칙의 대상이면 한 명으로 센다
  const people = (status: 'PENDING' | 'APPROVED') => new Set(rewards.groups.flatMap((g) =>
    g.candidates.filter((c) => c.status === status).map((c) => c.memberId))).size;

  const approve = async () => {
    if (!(await confirm({
      title: `${monthLabel(month)} 보상을 ${people('PENDING')}명에게 지급할까요?`,
      description: '지급하면 이 달의 마감을 취소할 수 없어요.',
      confirmLabel: '지급하기',
    }))) return;
    void run(() => approveRewards(storeId, month), onChanged);
  };

  return (
    <section data-testid="reward-review" className="flex flex-col gap-3 rounded-2xl border border-violet-300 p-4 dark:border-violet-800">
    {confirmDialog}
      <button type="button" aria-expanded={open} onClick={() => setOpen(!open)}
        className="flex flex-wrap items-center justify-between gap-2 text-left">
        <span className="flex items-center gap-2 font-semibold">
          <Gift className="h-4 w-4 text-violet-500" />
          {total === 0 ? '보상 대상 없음' : approved > 0 && pending === 0
            ? `보상 지급 완료 · ${people('APPROVED')}명`
            : `보상 대상 ${people('PENDING')}명 · 검토하기`}
        </span>
        <ChevronDown className={`h-4 w-4 transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>

      {rewards.skippedRules.length > 0 && (
        <p className="flex items-start gap-1.5 text-xs text-amber-700 dark:text-amber-400">
          <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0" />
          쿠폰 종류가 중지돼 계산되지 않은 규칙: {rewards.skippedRules.map((r) => `${r.ruleName}(${r.couponName})`).join(', ')}
        </p>
      )}
      <FormError message={error?.message} details={error?.details} />

      {open && (
        <div className="flex flex-col gap-4">
          {rewards.groups.length === 0 && <p className="text-sm text-muted-foreground">켜진 규칙의 조건을 만족한 {josa(terms.member, '이')} 없어요.</p>}
          {rewards.groups.map((g) => (
            <div key={g.ruleId} className="flex flex-col gap-2">
              <div>
                <p className="text-sm font-semibold">{g.ruleName} → {couponLabel(g.couponName, g.quantity)}</p>
                <p className="text-xs text-muted-foreground">{conditionLabel({ ...g, type: g.ruleType })}</p>
              </div>
              <ul className="flex flex-col divide-y divide-border rounded-xl border border-border">
                {g.candidates.map((c) => (
                  <li key={c.candidateId} data-testid="reward-candidate" className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 text-sm">
                    <label htmlFor={`reward-candidate-${c.candidateId}`} className="flex cursor-pointer items-center gap-2">
                      <input type="checkbox" id={`reward-candidate-${c.candidateId}`} className="accent-violet-600"
                        checked={c.status !== 'EXCLUDED'}
                        disabled={!isOwner || busy || c.status === 'APPROVED'}
                        onChange={(e) => void run(() => setRewardCandidateExcluded(storeId, c.candidateId, !e.target.checked))} />
                      <span className="font-medium">{c.memberName}</span>
                    </label>
                    <span className="text-xs text-muted-foreground tabular-nums">
                      일정 {c.scheduleCount}회 · 출근 {c.workDayCount}일 · 실근무 {hoursLabel(c.workMinutes)}
                      {g.ruleType === 'SHIFT_COVER' && ` · 대타 ${c.swapCoveredCount}회`}
                      {c.status === 'APPROVED' && <span className="ml-2 font-medium text-emerald-600">지급됨</span>}
                      {c.status === 'EXCLUDED' && (
                        <span className="ml-2 text-muted-foreground">제외{c.excludeReason ? ` · ${c.excludeReason}` : ''}</span>
                      )}
                    </span>
                  </li>
                ))}
              </ul>
            </div>
          ))}
          {isOwner && pending > 0 && (
            <div className="flex flex-wrap items-center gap-3">
              <button type="button" disabled={busy} className={buttonStyles.primarySmall} onClick={approve}>
                {busy ? '지급 중...' : `${people('PENDING')}명에게 지급`}
              </button>
              <span className="text-xs text-muted-foreground">체크를 해제한 {josa(terms.member, '은')} 지급하지 않아요. 지급 후에는 마감을 취소할 수 없어요.</span>
            </div>
          )}
          {!isOwner && pending > 0 && <p className="text-xs text-muted-foreground">보상 지급은 {terms.owner}이 승인해요.</p>}
        </div>
      )}
    </section>
  );
}
