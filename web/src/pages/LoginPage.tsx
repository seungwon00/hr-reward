import React, { useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { login } from '@/api/auth';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { SignInPage } from '@/components/ui/sign-in';
import { afterLoginPath, signUpPath } from '@/lib/nextPath';

export default function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
  // 로그인이 필요한 화면에서 넘어왔으면 로그인 후 그 화면으로 돌아간다
  const next = useSearchParams()[0].get('next');
  const signedUp = (location.state as { signedUp?: boolean } | null)?.signedUp === true;
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSignIn = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    setError(null);
    setSubmitting(true);

    try {
      await login(
        {
          email: String(formData.get('email') ?? ''),
          password: String(formData.get('password') ?? ''),
        },
        formData.get('rememberMe') === 'on',
      );
      navigate(afterLoginPath(next), { replace: true });
    } catch (e) {
      setError(toErrorView(e));
      setSubmitting(false);
    }
  };

  return (
    <SignInPage
      notice={signedUp && !error ? '회원가입이 완료되었습니다. 로그인해 주세요.' : null}
      errorMessage={error?.message}
      errorDetails={error?.details}
      submitting={submitting}
      onSignIn={handleSignIn}
      onResetPassword={() => console.log('비밀번호 찾기 클릭')}
      onCreateAccount={() => navigate(signUpPath(next))}
    />
  );
}
