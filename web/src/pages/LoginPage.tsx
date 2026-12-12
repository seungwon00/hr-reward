import React, { useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { login } from '@/api/auth';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { SignInPage } from '@/components/ui/sign-in';
import { afterLoginPath, signUpPath } from '@/lib/nextPath';

function loginNotice(signedUp: boolean, passwordReset: boolean): string | null {
  if (passwordReset) return '비밀번호가 바뀌었어요. 모든 기기에서 로그아웃되었어요.';
  if (signedUp) return '회원가입이 완료되었어요. 인증 코드를 메일로 보냈어요. 로그인한 뒤 이메일 인증을 해 주세요.';
  return null;
}

export default function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
  // 로그인이 필요한 화면에서 넘어왔으면 로그인 후 그 화면으로 돌아간다
  const next = useSearchParams()[0].get('next');
  const state = location.state as { signedUp?: boolean; passwordReset?: boolean } | null;
  const signedUp = state?.signedUp === true;
  const passwordReset = state?.passwordReset === true;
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
      notice={error ? null : loginNotice(signedUp, passwordReset)}
      errorMessage={error?.message}
      errorDetails={error?.details}
      submitting={submitting}
      onSignIn={handleSignIn}
      onResetPassword={() => navigate('/forgot-password')}
      onCreateAccount={() => navigate(signUpPath(next))}
    />
  );
}
