import { useEffect, useState } from 'react';
import { getCouponTemplates, issueCoupons, type CouponTemplate } from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { CouponPolicyNotice, INPUT } from '@/components/coupon/coupon-shared';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { useCurrentUser } from '@/lib/currentUser';
import { issueBlockers, issueButtonLabel, MAX_QUANTITY } from '@/lib/coupon';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { josa } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

const MAX_RECIPIENTS = 50;

/**
 * 수동 지급(칭찬): 쿠폰 종류 → 받을 직원(여러 명) → 1인당 장수 → 사유. 1장 = 1회 사용이라 장수만큼 따로 발급된다.
 * 받을 수 있는 사람은 근무 중인 직원·매니저 중 본인을 뺀 사람 (사장님 제외, 서버도 같은 규칙으로 확인)
 */
export function IssuePanel({ storeId, tabs, onIssued }: { storeId: number; tabs: React.ReactNode; onIssued: () => void }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const me = useCurrentUser();
  const [templates, setTemplates] = useState<CouponTemplate[] | null>(null);
  const [members, setMembers] = useState<StoreMember[]>([]);
  const [templateId, setTemplateId] = useState<number | null>(null);
  const [selected, setSelected] = useState<Set<number>>(new Set());
  const [reason, setReason] = useState('');
  const [quantity, setQuantity] = useState(1);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    let ignore = false;
    Promise.all([getCouponTemplates(storeId), getMembers(storeId, 'ACTIVE')])
      .then(([t, m]) => {
        if (ignore) return;
        setTemplates(t);
        setTemplateId(t[0]?.templateId ?? null);
        setMembers(m);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const recipients = members.filter((m) => m.role !== 'OWNER' && m.userId !== me?.userId);
  const allSelected = recipients.length > 0 && recipients.every((m) => selected.has(m.memberId));

  const toggle = (memberId: number) =>
    setSelected((prev) => {
      const next = new Set(prev);
      if (next.has(memberId)) next.delete(memberId);
      else next.add(memberId);
      return next;
    });

  const blockers = issueBlockers({ people: selected.size, quantity });

  const submit = async () => {
    const template = templates?.find((t) => t.templateId === templateId);
    if (!template || blockers.length > 0) return;
    if (!(await confirm({
      title: `"${template.name}" 쿠폰을 ${issueButtonLabel(selected.size, quantity)}할까요?`,
      confirmLabel: issueButtonLabel(selected.size, quantity),
    }))) return;
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      const issued = await issueCoupons(storeId, template.templateId, [...selected], reason, quantity);
      setNotice(`${selected.size}명에게 "${template.name}" 쿠폰을 ${quantity}장씩, 총 ${issued.length}장 지급했어요.`);
      setSelected(new Set());
      setReason('');
      setQuantity(1);
      onIssued();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Panel title="쿠폰 지급" action={tabs}>
    {confirmDialog}
      <form className="flex flex-col gap-5" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
        <CouponPolicyNotice />
        {notice && <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>}
        <FormError message={error?.message} details={error?.details} />
        {templates === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {templates?.length === 0 && (
          <p className="text-sm text-muted-foreground">지급할 수 있는 쿠폰 종류가 없어요. "쿠폰 종류" 탭에서 먼저 만들어 주세요.</p>
        )}
        {templates && templates.length > 0 && (
          <>
            <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              쿠폰 종류
              <select value={templateId ?? ''} onChange={(e) => setTemplateId(Number(e.target.value))} className={`${INPUT} text-foreground`}>
                {templates.map((t) => (
                  <option key={t.templateId} value={t.templateId}>{t.name} · {t.validDays}일</option>
                ))}
              </select>
            </label>

            <fieldset className="flex flex-col gap-2">
              <legend className="mb-1 flex w-full items-center justify-between text-sm font-medium text-muted-foreground">
                <span>받을 {terms.member} <span className="tabular-nums text-foreground">{selected.size}</span>명</span>
                {recipients.length > 0 && (
                  <button type="button" className="text-xs font-medium text-violet-600 hover:underline"
                    onClick={() => setSelected(allSelected ? new Set() : new Set(recipients.slice(0, MAX_RECIPIENTS).map((m) => m.memberId)))}>
                    {allSelected ? '전체 해제' : '전체 선택'}
                  </button>
                )}
              </legend>
              {recipients.length === 0 ? (
                <p className="text-sm text-muted-foreground">쿠폰을 받을 수 있는 {josa(terms.member, '이')} 없어요. ({josa(terms.owner, '과')} 본인은 받을 수 없어요)</p>
              ) : (
                <ul className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                  {recipients.map((m) => (
                    <li key={m.memberId}>
                      {/* 카드 전체를 눌러 고르고(htmlFor), 이름은 직원 이름, 역할은 설명으로 읽힌다 */}
                      <label htmlFor={`recipient-${m.memberId}`} className="flex cursor-pointer items-center gap-2 rounded-xl border border-border px-3 py-2 text-sm has-[:checked]:border-violet-400 has-[:checked]:bg-violet-500/5">
                        <input type="checkbox" id={`recipient-${m.memberId}`} checked={selected.has(m.memberId)}
                          onChange={() => toggle(m.memberId)} aria-labelledby={`recipient-${m.memberId}-name`}
                          aria-describedby={`recipient-${m.memberId}-role`}
                          disabled={!selected.has(m.memberId) && selected.size >= MAX_RECIPIENTS} className="accent-violet-600" />
                        <span id={`recipient-${m.memberId}-name`} className="font-medium">{m.name}</span>
                        <span id={`recipient-${m.memberId}-role`} className="text-xs text-muted-foreground">{terms.role[m.role]}</span>
                      </label>
                    </li>
                  ))}
                </ul>
              )}
            </fieldset>

            <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              1인당 장수
              <span className="flex items-center gap-2">
                <select value={quantity} onChange={(e) => setQuantity(Number(e.target.value))}
                  className={`${INPUT} w-24 tabular-nums text-foreground`}>
                  {Array.from({ length: MAX_QUANTITY }, (_, i) => i + 1).map((n) => <option key={n} value={n}>{n}장</option>)}
                </select>
                <span className="text-xs font-normal">1장에 1번 쓸 수 있어요. 장수만큼 따로 지급돼요.</span>
              </span>
            </label>

            <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              지급 사유 (선택)
              <input maxLength={100} value={reason} onChange={(e) => setReason(e.target.value)}
                placeholder="예: 대타 고마워요" className={`${INPUT} text-foreground`} />
            </label>

            <div className="flex flex-wrap items-center gap-3">
              <button type="submit" disabled={busy || blockers.length > 0} aria-describedby="issue-blockers"
                className={buttonStyles.primarySmall}>
                {busy ? '지급 중...' : issueButtonLabel(selected.size, quantity)}
              </button>
              {/* 버튼을 누를 수 없을 때 이유를 바로 옆에 */}
              {blockers.length > 0 && (
                <ul id="issue-blockers" data-testid="issue-blockers" className="flex flex-col text-sm text-amber-700 dark:text-amber-400">
                  {blockers.map((b) => <li key={b}>{b}</li>)}
                </ul>
              )}
            </div>
          </>
        )}
      </form>
    </Panel>
  );
}
