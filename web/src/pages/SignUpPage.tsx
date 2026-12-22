import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { signUp } from '@/api/auth';
import { ApiError } from '@/api/client';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { getTerms, type Terms } from '@/api/terms';
import { SignUpPage as SignUpForm } from '@/components/ui/sign-up';
import { afterSignUpPath } from '@/lib/afterSignUp';
import { loginPath } from '@/lib/nextPath';
import {
  requiredTermsChecked,
  toAgreedTerms,
  toggleAllTerms,
  toggleTerms,
  type CheckedTerms,
} from '@/lib/termsAgreement';

// 가입 화면을 열어 둔 사이 약관이 개정됨 → 약관을 다시 불러와 새로 동의받는다
const TERMS_VERSION_OUTDATED = 'A010';

export default function SignUpPage() {
  const navigate = useNavigate();
  // 로그인 화면에서 이어 받은 돌아갈 경로. 가입 후 인증 화면(실패하면 로그인 화면)으로 다시 넘긴다
  const next = useSearchParams()[0].get('next');
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [terms, setTerms] = useState<Terms[] | null>(null);
  const [termsError, setTermsError] = useState<string | null>(null);
  const [checked, setChecked] = useState<CheckedTerms>(new Set());

  const fetchTerms = useCallback((ignored: () => boolean = () => false) => getTerms()
    .then((result) => !ignored() && setTerms(result))
    .catch((e: unknown) => !ignored() && setTermsError(toErrorView(e).message)), []);

  useEffect(() => {
    let ignore = false;
    void fetchTerms(() => ignore);
    return () => {
      ignore = true;
    };
  }, [fetchTerms]);

  // 다시 불러오기(실패 후 재시도, 약관 개정): 이전 체크는 새 약관에 대한 동의가 아니므로 지운다
  const reloadTerms = async () => {
    setTerms(null);
    setTermsError(null);
    setChecked(new Set());
    await fetchTerms();
  };

  const handleSignUp = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!terms) return;
    const formData = new FormData(event.currentTarget);
    const password = String(formData.get('password') ?? '');

    if (password !== formData.get('passwordConfirm')) {
      setError({ message: '비밀번호가 일치하지 않습니다.', details: [] });
      return;
    }
    setError(null);
    setSubmitting(true);

    const email = String(formData.get('email') ?? '');
    try {
      await signUp({
        name: String(formData.get('name') ?? ''),
        email,
        phone: String(formData.get('phone') ?? '').replace(/-/g, ''),
        password,
        agreedTerms: toAgreedTerms(terms, checked),
      });
    } catch (e) {
      setError(toErrorView(e));
      setSubmitting(false);
      if (e instanceof ApiError && e.code === TERMS_VERSION_OUTDATED) await reloadTerms();
      return;
    }
    navigate(await afterSignUpPath(email, password, next), { replace: true, state: { signedUp: true } });
  };

  return (
    <SignUpForm
      errorMessage={error?.message}
      errorDetails={error?.details}
      submitting={submitting}
      canSubmit={terms !== null && requiredTermsChecked(terms, checked)}
      terms={terms}
      termsError={termsError}
      checked={checked}
      onToggle={(type) => setChecked((prev) => toggleTerms(prev, type))}
      onToggleAll={(on) => setChecked(toggleAllTerms(terms ?? [], on))}
      onRetryTerms={() => void reloadTerms()}
      onSignUp={handleSignUp}
      onSignIn={() => navigate(loginPath(next))}
    />
  );
}
