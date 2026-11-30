import React, { useEffect, useState } from 'react';
import { Check, Copy } from 'lucide-react';
import { ApiError } from '@/api/client';
import type { ErrorView } from '@/api/errorMessage';
import { getInvitation, issueInvitation, revokeInvitation, type Invitation } from '@/api/store';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError, GlassInputWrapper } from '@/components/ui/auth-shared';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const formatDateTime = (value: string) =>
  new Date(value).toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' });

export function InvitationPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  // undefined: 불러오는 중, null: 활성 코드 없음
  const [invitation, setInvitation] = useState<Invitation | null | undefined>(undefined);
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);
  const [copied, setCopied] = useState(false);
  // 만료 표시 기준 시각. 화면을 연 시점 기준이면 충분하다
  const [now] = useState(() => Date.now());

  useEffect(() => {
    let ignore = false;
    getInvitation(storeId)
      .then((result) => !ignore && setInvitation(result))
      .catch((e: unknown) => {
        if (ignore) return;
        if (e instanceof ApiError && e.code === 'I004') setInvitation(null);
        else setError(handleError(e));
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const run = async (action: () => Promise<void>) => {
    setError(null);
    setBusy(true);
    try {
      await action();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const handleIssue = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (invitation && !window.confirm('새 코드를 발급하면 지금 코드는 더 이상 쓸 수 없어요. 재발급할까요?')) return;
    const formData = new FormData(event.currentTarget);
    const maxUses = String(formData.get('maxUses') ?? '').trim();
    void run(async () => {
      setInvitation(await issueInvitation(storeId, {
        maxUses: maxUses === '' ? null : Number(maxUses),
        expiresInDays: Number(formData.get('expiresInDays') ?? 7),
      }));
    });
  };

  const handleRevoke = () => {
    if (!window.confirm('초대 코드를 폐기할까요? 이 코드로는 더 이상 가입할 수 없어요.')) return;
    void run(async () => {
      await revokeInvitation(storeId);
      setInvitation(null);
    });
  };

  const handleCopy = async () => {
    if (!invitation) return;
    await navigator.clipboard.writeText(invitation.code);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 2000);
  };

  const expired = invitation ? new Date(invitation.expiresAt).getTime() <= now : false;

  return (
    <Panel title="초대 코드">
      <div className="flex flex-col gap-5">
        {invitation === undefined && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {invitation === null && (
          <p className="text-sm text-muted-foreground">활성 초대 코드가 없어요. 코드를 발급해 직원에게 알려 주세요.</p>
        )}
        {invitation && (
          <div className="flex flex-col gap-3 rounded-2xl bg-gradient-to-br from-violet-500/10 to-sky-400/10 p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <code data-testid="invitation-code" className="text-3xl font-semibold tracking-[0.25em]">{invitation.code}</code>
              <div className="flex gap-2">
                <button type="button" onClick={handleCopy} className={`${buttonStyles.secondary} flex items-center gap-2 bg-background`}>
                  {copied ? <Check className="h-4 w-4 text-violet-600" /> : <Copy className="h-4 w-4" />}
                  {copied ? '복사됨' : '복사'}
                </button>
                <button type="button" onClick={handleRevoke} disabled={busy} className={`${buttonStyles.danger} bg-background`}>
                  폐기
                </button>
              </div>
            </div>
            <p className="text-sm text-muted-foreground">
              사용 {invitation.usedCount}{invitation.maxUses !== null ? ` / ${invitation.maxUses}회` : '회 (무제한)'}
              {' · '}
              {expired
                ? <span className="text-destructive">만료됨 ({formatDateTime(invitation.expiresAt)})</span>
                : `${formatDateTime(invitation.expiresAt)}까지`}
            </p>
          </div>
        )}

        <form onSubmit={handleIssue} className="flex flex-wrap items-end gap-3">
          <label className="flex flex-col gap-1 text-sm text-muted-foreground">
            최대 사용 횟수
            <GlassInputWrapper>
              <input name="maxUses" type="number" min={1} max={1000} placeholder="무제한"
                className="w-32 bg-transparent p-3 text-sm text-foreground rounded-2xl focus:outline-none" />
            </GlassInputWrapper>
          </label>
          <label className="flex flex-col gap-1 text-sm text-muted-foreground">
            유효 기간(일)
            <GlassInputWrapper>
              <input name="expiresInDays" type="number" min={1} max={30} defaultValue={7} required
                className="w-24 bg-transparent p-3 text-sm text-foreground rounded-2xl focus:outline-none" />
            </GlassInputWrapper>
          </label>
          <button type="submit" disabled={busy || invitation === undefined} className={`${buttonStyles.primary} text-sm`}>
            {invitation ? '재발급' : '코드 발급'}
          </button>
        </form>

        <FormError message={error?.message} details={error?.details} />
      </div>
    </Panel>
  );
}
