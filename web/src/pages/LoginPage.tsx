import React, { useState } from 'react';
import { useLocation, useNavigate, useSearchParams } from 'react-router';
import { login } from '@/api/auth';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { SignInPage } from '@/components/ui/sign-in';
import { currentUserStore } from '@/lib/currentUser';
import { loginNotice, type LoginNoticeState } from '@/lib/loginNotice';
import { afterLoginPath, signUpPath } from '@/lib/nextPath';
import { isStudentAccount, mayBeTemporaryPassword, temporaryPasswordHint } from '@/lib/studentAccount';

export default function LoginPage() {
  const navigate = useNavigate();
  const location = useLocation();
  // 로그인이 필요한 화면에서 넘어왔으면 로그인 후 그 화면으로 돌아간다 (학생 계정은 언제나 학생 화면)
  const next = useSearchParams()[0].get('next');
  const state = location.state as LoginNoticeState | null;
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSignIn = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    const identifier = String(formData.get('email') ?? '');
    const password = String(formData.get('password') ?? '');
    setError(null);
    setSubmitting(true);

    try {
      await login({ email: identifier, password }, formData.get('rememberMe') === 'on');
    } catch (e) {
      setError(toErrorView(e));
      setSubmitting(false);
      return;
    }
    // 계정 종류를 알아야 어디로 갈지 정한다. 못 불러오면 기본 경로로 보내고 각 화면의 가드가 다시 판단한다
    await currentUserStore.load().catch(() => undefined);
    if (isStudentAccount(currentUserStore.get())) {
      temporaryPasswordHint.set(mayBeTemporaryPassword(identifier, password));
      navigate('/student', { replace: true });
      return;
    }
    temporaryPasswordHint.set(false);
    navigate(afterLoginPath(next), { replace: true });
  };

  return (
    <SignInPage
      notice={error ? null : loginNotice(state)}
      errorMessage={error?.message}
      errorDetails={error?.details}
      submitting={submitting}
      onSignIn={handleSignIn}
      onResetPassword={() => navigate('/forgot-password')}
      onCreateAccount={() => navigate(signUpPath(next))}
      onStudentSignUp={() => navigate('/student-signup')}
    />
  );
}
