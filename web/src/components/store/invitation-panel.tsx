import React, { useEffect, useState } from 'react';
import { Check, Copy, SlidersHorizontal } from 'lucide-react';
import { ApiError } from '@/api/client';
import type { ErrorView } from '@/api/errorMessage';
import {
  getInvitation, issueInvitation, revokeInvitation, type Invitation, type InvitationIssueRequest,
} from '@/api/store';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError, GlassInputWrapper } from '@/components/ui/auth-shared';
import { NumberFieldError, NumberInput } from '@/components/ui/number-input';
import { useNumberField } from '@/lib/numberField';
import { remainingLabel } from '@/lib/time';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { useOrgTerms } from '@/lib/useOrgTerms';

const DEFAULT_EXPIRES_IN_DAYS = 7;

const formatDateTime = (value: string) =>
  new Date(value).toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' });

export function InvitationPanel({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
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
  const issue = async (request: InvitationIssueRequest) => {
    if (invitation && !(await confirm({
      title: '새 코드로 재발급할까요?', description: '기존 코드는 더 이상 사용할 수 없어요.', confirmLabel: '재발급',
    }))) return;
    void run(async () => {
      setInvitation(await issueInvitation(storeId, request));
      setShowSettings(false);
    });
  };

  // 같은 설정(최대 사용 횟수)으로 바로 재발급. 유효 기간은 기본 7일
  const handleQuickIssue = () =>
    issue({ maxUses: invitation?.maxUses ?? null, expiresInDays: DEFAULT_EXPIRES_IN_DAYS });

  const handleRevoke = async () => {
    if (!(await confirm({
      title: '초대 코드를 폐기할까요?', description: '기존 코드는 더 이상 사용할 수 없어요.', confirmLabel: '폐기', danger: true,
    }))) return;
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
    <Section title="초대 코드">
    {confirmDialog}
      <div className="flex flex-col gap-5">
        {invitation === undefined && <LoadingBlock lines={2} />}
        {invitation === null && (
          <p className="text-sm text-muted-foreground">활성 초대 코드가 없어요. 코드를 발급해 {terms.member}에게 알려 주세요.</p>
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
          <IssueSettingsForm initialMaxUses={invitation?.maxUses ?? null} verb={verb} busy={busy}
            onIssue={issue} onCancel={() => setShowSettings(false)} />
        )}

        <FormError message={error?.message} details={error?.details} />
      </div>
    </Section>
  );
}

// 최대 사용 횟수는 비우면 무제한. 펼칠 때마다 새로 그려서 현재 코드의 설정으로 시작한다
function IssueSettingsForm({ initialMaxUses, verb, busy, onIssue, onCancel }: {
  initialMaxUses: number | null;
  verb: string;
  busy: boolean;
  onIssue: (request: InvitationIssueRequest) => void;
  onCancel: () => void;
}) {
  const maxUses = useNumberField(initialMaxUses, { min: 1, max: 1000, optional: true, unit: '회' });
  const expiresInDays = useNumberField(DEFAULT_EXPIRES_IN_DAYS, { min: 1, max: 30, unit: '일' });
  const invalid = maxUses.error !== null || expiresInDays.error !== null;

  const submit = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (invalid || expiresInDays.value === null) return;
    onIssue({ maxUses: maxUses.value, expiresInDays: expiresInDays.value });
  };

  return (
    <form onSubmit={submit} className="flex flex-col gap-4 rounded-2xl border border-border p-4">
      <div className="flex flex-wrap gap-3">
        <div className="flex flex-col gap-1 text-sm text-muted-foreground">
          <label htmlFor="invitation-max-uses">최대 사용 횟수</label>
          <GlassInputWrapper>
            <NumberInput id="invitation-max-uses" name="maxUses" field={maxUses} placeholder="무제한"
              className="w-32 bg-transparent p-3 text-sm text-foreground rounded-2xl focus:outline-none" />
          </GlassInputWrapper>
          <NumberFieldError id="invitation-max-uses" field={maxUses} />
        </div>
        <div className="flex flex-col gap-1 text-sm text-muted-foreground">
          <label htmlFor="invitation-expires-in-days">유효 기간(일)</label>
          <GlassInputWrapper>
            <NumberInput id="invitation-expires-in-days" name="expiresInDays" field={expiresInDays}
              className="w-24 bg-transparent p-3 text-sm text-foreground rounded-2xl focus:outline-none" />
          </GlassInputWrapper>
          <NumberFieldError id="invitation-expires-in-days" field={expiresInDays} />
        </div>
      </div>
      <div className="flex gap-2">
        <button type="submit" disabled={busy || invalid} className={`${buttonStyles.primary} text-sm`}>이 설정으로 {verb}</button>
        <button type="button" onClick={onCancel} className={buttonStyles.secondary}>취소</button>
      </div>
    </form>
  );
}
