import { useEffect, useState } from 'react';
import { getCouponTemplates, issueCoupons, type CouponTemplate } from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { CouponPolicyNotice, INPUT } from '@/components/coupon/coupon-shared';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { useCurrentUser } from '@/lib/currentUser';
import { ROLE_LABEL } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const MAX_RECIPIENTS = 50;

/**
 * 수동 지급(칭찬): 쿠폰 종류 → 받을 직원(여러 명) → 사유.
 * 받을 수 있는 사람은 근무 중인 직원·매니저 중 본인을 뺀 사람 (사장님 제외, 서버도 같은 규칙으로 확인)
 */
export function IssuePanel({ storeId, tabs, onIssued }: { storeId: number; tabs: React.ReactNode; onIssued: () => void }) {
  const handleError = useApiErrorHandler();
  const me = useCurrentUser();
  const [templates, setTemplates] = useState<CouponTemplate[] | null>(null);
  const [members, setMembers] = useState<StoreMember[]>([]);
  const [templateId, setTemplateId] = useState<number | null>(null);
  const [selected, setSelected] = useState<Set<number>>(new Set());
  const [reason, setReason] = useState('');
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

  const submit = async () => {
    const template = templates?.find((t) => t.templateId === templateId);
    if (!template || selected.size === 0) return;
    if (!window.confirm(`"${template.name}" 쿠폰을 ${selected.size}명에게 지급할까요?`)) return;
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      const issued = await issueCoupons(storeId, template.templateId, [...selected], reason);
      setNotice(`${issued.length}명에게 "${template.name}" 쿠폰을 지급했어요.`);
      setSelected(new Set());
      setReason('');
      onIssued();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Panel title="쿠폰 지급" action={tabs}>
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
                <span>받을 직원 <span className="tabular-nums text-foreground">{selected.size}</span>명</span>
                {recipients.length > 0 && (
                  <button type="button" className="text-xs font-medium text-violet-600 hover:underline"
                    onClick={() => setSelected(allSelected ? new Set() : new Set(recipients.slice(0, MAX_RECIPIENTS).map((m) => m.memberId)))}>
                    {allSelected ? '전체 해제' : '전체 선택'}
                  </button>
                )}
              </legend>
              {recipients.length === 0 ? (
                <p className="text-sm text-muted-foreground">쿠폰을 받을 수 있는 직원이 없어요. (사장님과 본인은 받을 수 없어요)</p>
              ) : (
                <ul className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
                  {recipients.map((m) => (
                    <li key={m.memberId}>
                      <label className="flex cursor-pointer items-center gap-2 rounded-xl border border-border px-3 py-2 text-sm has-[:checked]:border-violet-400 has-[:checked]:bg-violet-500/5">
                        <input type="checkbox" checked={selected.has(m.memberId)} onChange={() => toggle(m.memberId)}
                          disabled={!selected.has(m.memberId) && selected.size >= MAX_RECIPIENTS} className="accent-violet-600" />
                        <span className="font-medium">{m.name}</span>
                        <span className="text-xs text-muted-foreground">{ROLE_LABEL[m.role]}</span>
                      </label>
                    </li>
                  ))}
                </ul>
              )}
            </fieldset>

            <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
              지급 사유
              <input required maxLength={100} value={reason} onChange={(e) => setReason(e.target.value)}
                placeholder="예: 대타 고마워요" className={`${INPUT} text-foreground`} />
            </label>

            <div>
              <button type="submit" disabled={busy || selected.size === 0 || reason.trim() === ''} className={buttonStyles.primarySmall}>
                {busy ? '지급 중...' : `${selected.size}명에게 지급`}
              </button>
            </div>
          </>
        )}
      </form>
    </Panel>
  );
}
