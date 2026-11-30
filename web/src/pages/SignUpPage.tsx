import React, { useState } from 'react';
import { useNavigate } from 'react-router';
import { signUp } from '@/api/auth';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { SignUpPage as SignUpForm } from '@/components/ui/sign-up';

export default function SignUpPage() {
  const navigate = useNavigate();
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSignUp = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    const password = String(formData.get('password') ?? '');

    if (password !== formData.get('passwordConfirm')) {
      setError({ message: '비밀번호가 일치하지 않습니다.', details: [] });
      return;
    }
    setError(null);
    setSubmitting(true);

    try {
      await signUp({
        name: String(formData.get('name') ?? ''),
        email: String(formData.get('email') ?? ''),
        phone: String(formData.get('phone') ?? '').replace(/-/g, ''),
        password,
      });
      navigate('/login', { replace: true, state: { signedUp: true } });
    } catch (e) {
      setError(toErrorView(e));
      setSubmitting(false);
    }
  };

  return (
    <SignUpForm
      errorMessage={error?.message}
      errorDetails={error?.details}
      submitting={submitting}
      onSignUp={handleSignUp}
      onSignIn={() => navigate('/login')}
    />
  );
}
