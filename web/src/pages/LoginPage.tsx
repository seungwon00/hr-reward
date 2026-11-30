import React, { useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { login } from '@/api/auth';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { SignInPage } from '@/components/ui/sign-in';

export default function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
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
      // TODO: 매장 선택 화면으로 변경
      navigate('/home', { replace: true });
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
      onCreateAccount={() => navigate('/signup')}
    />
  );
}
