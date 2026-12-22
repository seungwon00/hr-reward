import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { logout, sendVerificationCode, verifyEmail } from '@/api/auth';
import { ApiError, reissue } from '@/api/client';
import type { ErrorView } from '@/api/errorMessage';
import { Field, FormError, FormLayout } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { currentUserStore, useCurrentUser } from '@/lib/currentUser';
import { safeNextPath } from '@/lib/nextPath';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { isCompleteCode, normalizeCode, RESEND_COOLDOWN_SECONDS, resendLabel } from '@/lib/verificationCode';

const DEFAULT_AFTER_VERIFY = '/stores';

export default function VerifyEmailPage() {
  const navigate = useNavigate();
  const handleError = useApiErrorHandler();
  const me = useCurrentUser();
  // 인증 전에 들어가려던 화면(초대 코드 링크 등)이 있으면 인증 후 그 화면으로 돌아간다
  const next = safeNextPath(useSearchParams()[0].get('next')) ?? DEFAULT_AFTER_VERIFY;
  const [code, setCode] = useState('');
  const [error, setError] = useState<ErrorView | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [sending, setSending] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const [loggingOut, setLoggingOut] = useState(false);

  useEffect(() => {
    if (cooldown <= 0) return;
    const timer = setTimeout(() => setCooldown((s) => s - 1), 1000);
    return () => clearTimeout(timer);
  }, [cooldown]);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!isCompleteCode(code)) return;
    setError(null);
    setNotice(null);
    setSubmitting(true);
    try {
      await verifyEmail(code);
      // 지금 토큰에는 인증 전이 담겨 있어 서버가 막는다(403 A008) → 재발급해 인증됨이 담긴 토큰으로 바꾼다.
      // 사용자 정보도 다시 받아 라우트 가드가 바로 통과시키게 한다.
      // 둘 다 실패해도 인증은 끝났으므로 이동한다 (API가 403 A008이면 재발급 후 다시 보내고, 다음 화면에서 다시 불러옴)
      await reissue().catch(() => undefined);
      await currentUserStore.refresh().catch(() => currentUserStore.clear());
      navigate(next, { replace: true, state: { notice: '이메일 인증이 완료되었어요.' } });
    } catch (e) {
      setError(handleError(e));
      setSubmitting(false);
    }
  };

  const handleResend = async () => {
    setError(null);
    setNotice(null);
    setSending(true);
    try {
      await sendVerificationCode();
      setCode('');
      setNotice('새 인증 코드를 보냈어요. 이전 코드는 더 이상 쓸 수 없어요.');
      setCooldown(RESEND_COOLDOWN_SECONDS);
    } catch (e) {
      // 60초 안에 다시 누르면 서버가 남은 시간(Retry-After)을 알려 준다
      if (e instanceof ApiError && e.status === 429 && e.retryAfterSeconds !== null) setCooldown(e.retryAfterSeconds);
      setError(handleError(e));
    } finally {
      setSending(false);
    }
  };

  const handleSwitchAccount = async () => {
    setLoggingOut(true);
    await logout();
    navigate('/login', { replace: true });
  };

  // 방금 인증해서 이동하는 중(submitting)에는 이 안내를 띄우지 않는다
  if (me?.emailVerified && !submitting) {
    return (
      <FormLayout title="이메일 인증" description="이미 인증된 이메일이에요.">
        <Link to={next} className={`${buttonStyles.primary} animate-element animate-delay-300 text-center`}>계속하기</Link>
      </FormLayout>
    );
  }

  return (
    <FormLayout
      title="이메일 인증"
      description={me ? `${me.email}로 보낸 6자리 인증 코드를 입력하세요. 코드는 10분 동안 쓸 수 있어요. 인증을 마치면 서비스를 이용할 수 있어요.`
        : '메일로 받은 6자리 인증 코드를 입력하세요. 코드는 10분 동안 쓸 수 있어요. 인증을 마치면 서비스를 이용할 수 있어요.'}
    >
      <form className="space-y-4" onSubmit={handleSubmit}>
        <Field className="animate-element animate-delay-300" id="code" name="code" label="인증 코드"
          placeholder="숫자 6자리" inputMode="numeric" autoComplete="one-time-code" required
          value={code} onChange={(e) => setCode(normalizeCode(e.target.value))}
          style={{ letterSpacing: '0.4em' }} />

        {notice && (
          <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>
        )}
        <FormError message={error?.message} details={error?.details} />

        <button type="submit" disabled={submitting || !isCompleteCode(code)} className="animate-element animate-delay-400 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
          {submitting ? '확인 중...' : '인증하기'}
        </button>
      </form>

      <div className="animate-element animate-delay-500 flex items-center justify-between text-sm">
        <button type="button" onClick={handleResend} disabled={sending || cooldown > 0}
          className="text-violet-500 hover:underline disabled:text-muted-foreground disabled:no-underline">
          {sending ? '보내는 중...' : resendLabel(cooldown)}
        </button>
        <button type="button" onClick={handleSwitchAccount} disabled={loggingOut}
          className="text-muted-foreground hover:underline disabled:no-underline">
          {loggingOut ? '로그아웃 중...' : '다른 계정으로 로그인'}
        </button>
      </div>
    </FormLayout>
  );
}
