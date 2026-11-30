import React, { useEffect, useState } from 'react';
import { Check, Copy, SlidersHorizontal } from 'lucide-react';
import { ApiError } from '@/api/client';
import type { ErrorView } from '@/api/errorMessage';
import {
  getInvitation, issueInvitation, revokeInvitation, type Invitation, type InvitationIssueRequest,
} from '@/api/store';
import { Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError, GlassInputWrapper } from '@/components/ui/auth-shared';
import { remainingLabel } from '@/lib/time';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const DEFAULT_EXPIRES_IN_DAYS = 7;
const REISSUE_CONFIRM = '기존 코드는 더 이상 사용할 수 없어요. 새 코드로 재발급할까요?';
const REVOKE_CONFIRM = '초대 코드를 폐기할까요? 기존 코드는 더 이상 사용할 수 없어요.';

const formatDateTime = (value: string) =>
  new Date(value).toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' });

export function InvitationPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  // undefined: 불러오는 중, null: 활성 코드 없음
  const [invitation, setInvitation] = useState<Invitation | null | undefined>(undefined);
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);
  const [copied, setCopied] = useState(false);
  // 최대 사용 횟수·유효 기간 입력칸은 "설정 변경 후 재발급"을 눌렀을 때만 펼친다
  const [showSettings, setShowSettings] = useState(false);
  // 남은 기간 계산 기준 시각. 화면을 연 시점 기준이면 충분하다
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

  // 활성 코드가 있으면 재발급이므로 확인을 받는다
  const issue = (request: InvitationIssueRequest) => {
    if (invitation && !window.confirm(REISSUE_CONFIRM)) return;
    void run(async () => {
      setInvitation(await issueInvitation(storeId, request));
      setShowSettings(false);
    });
  };

  // 같은 설정(최대 사용 횟수)으로 바로 재발급. 유효 기간은 기본 7일
  const handleQuickIssue = () =>
    issue({ maxUses: invitation?.maxUses ?? null, expiresInDays: DEFAULT_EXPIRES_IN_DAYS });

  const handleIssueWithSettings = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    const maxUses = String(formData.get('maxUses') ?? '').trim();
    issue({
      maxUses: maxUses === '' ? null : Number(maxUses),
      expiresInDays: Number(formData.get('expiresInDays') ?? DEFAULT_EXPIRES_IN_DAYS),
    });
  };

  const handleRevoke = () => {
    if (!window.confirm(REVOKE_CONFIRM)) return;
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

  const verb = invitation ? '재발급' : '발급';
  const remaining = invitation ? remainingLabel(invitation.expiresAt, now) : null;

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
            <p className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted-foreground">
              <span>사용 {invitation.usedCount}{invitation.maxUses !== null ? ` / ${invitation.maxUses}회` : '회 (무제한)'}</span>
              <span aria-hidden>·</span>
              {remaining ? (
                <>
                  <span>{formatDateTime(invitation.expiresAt)}까지</span>
                  <span data-testid="invitation-remaining" className="rounded-full bg-background px-2 py-0.5 text-xs font-medium text-violet-600">
                    {remaining}
                  </span>
                </>
              ) : (
                <span className="text-destructive">만료됨 ({formatDateTime(invitation.expiresAt)})</span>
              )}
            </p>
          </div>
        )}

        {invitation !== undefined && !showSettings && (
          <div className="flex flex-wrap gap-2">
            <button type="button" onClick={handleQuickIssue} disabled={busy} className={`${buttonStyles.primary} text-sm`}>
              {invitation ? '재발급' : '코드 발급'}
            </button>
            <button type="button" onClick={() => setShowSettings(true)} disabled={busy}
              className={`${buttonStyles.secondary} flex items-center gap-2`}>
              <SlidersHorizontal className="h-4 w-4" /> 설정 변경 후 {verb}
            </button>
          </div>
        )}

        {showSettings && (
          <form onSubmit={handleIssueWithSettings} className="flex flex-col gap-4 rounded-2xl border border-border p-4">
            <div className="flex flex-wrap gap-3">
              <label className="flex flex-col gap-1 text-sm text-muted-foreground">
                최대 사용 횟수
                <GlassInputWrapper>
                  <input name="maxUses" type="number" min={1} max={1000} placeholder="무제한"
                    defaultValue={invitation?.maxUses ?? undefined}
                    className="w-32 bg-transparent p-3 text-sm text-foreground rounded-2xl focus:outline-none" />
                </GlassInputWrapper>
              </label>
              <label className="flex flex-col gap-1 text-sm text-muted-foreground">
                유효 기간(일)
                <GlassInputWrapper>
                  <input name="expiresInDays" type="number" min={1} max={30} defaultValue={DEFAULT_EXPIRES_IN_DAYS} required
                    className="w-24 bg-transparent p-3 text-sm text-foreground rounded-2xl focus:outline-none" />
                </GlassInputWrapper>
              </label>
            </div>
            <div className="flex gap-2">
              <button type="submit" disabled={busy} className={`${buttonStyles.primary} text-sm`}>이 설정으로 {verb}</button>
              <button type="button" onClick={() => setShowSettings(false)} className={buttonStyles.secondary}>취소</button>
            </div>
          </form>
        )}

        <FormError message={error?.message} details={error?.details} />
      </div>
    </Panel>
  );
}
