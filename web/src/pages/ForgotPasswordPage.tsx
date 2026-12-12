import React, { useState } from 'react';
import { Link } from 'react-router';
import { requestPasswordReset } from '@/api/auth';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { Field, FormError, FormLayout } from '@/components/ui/auth-shared';

// 계정이 있는지 드러내지 않도록 결과 문구는 항상 같다 (서버도 항상 202)
const SENT_MESSAGE = '입력한 주소로 가입된 계정이 있으면 재설정 메일을 보냈어요. 30분 안에 링크를 눌러 주세요.';

export default function ForgotPasswordPage() {
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const email = String(new FormData(event.currentTarget).get('email') ?? '').trim();
    setError(null);
    setSubmitting(true);
    try {
      await requestPasswordReset(email);
      setSent(true);
    } catch (e) {
      setError(toErrorView(e));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <FormLayout title="비밀번호 찾기" description="가입한 이메일 주소를 입력하면 비밀번호 재설정 링크를 보내 드려요">
      {sent ? (
        <p role="status" className="animate-element animate-delay-300 rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">
          {SENT_MESSAGE}
        </p>
      ) : (
        <form className="space-y-4" onSubmit={handleSubmit}>
          <Field className="animate-element animate-delay-300" id="email" name="email" type="email" label="이메일"
            placeholder="이메일 주소를 입력하세요" autoComplete="email" required />

          <FormError message={error?.message} details={error?.details} />

          <button type="submit" disabled={submitting} className="animate-element animate-delay-400 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
            {submitting ? '보내는 중...' : '재설정 메일 받기'}
          </button>
        </form>
      )}
      <p className="animate-element animate-delay-500 text-center text-sm text-muted-foreground">
        <Link to="/login" className="text-violet-500 hover:underline">로그인으로 돌아가기</Link>
      </p>
    </FormLayout>
  );
}
