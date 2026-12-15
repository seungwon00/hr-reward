import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import type { ErrorView } from '@/api/errorMessage';
import { joinStore } from '@/api/store';
import { Field, FormError, FormLayout } from '@/components/ui/auth-shared';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

export default function StoreJoinPage() {
  const navigate = useNavigate();
  const handleError = useApiErrorHandler();
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const code = String(new FormData(event.currentTarget).get('code') ?? '').trim().toUpperCase();
    setError(null);
    setSubmitting(true);
    try {
      const joined = await joinStore(code);
      navigate('/stores', {
        replace: true,
        state: { notice: `${joined.storeName}에 가입 신청했어요. 관리자가 승인하면 이용할 수 있어요.` },
      });
    } catch (e) {
      setError(handleError(e));
      setSubmitting(false);
    }
  };

  return (
    <FormLayout title="초대 코드로 가입하기" description="초대해 준 분께 받은 8자리 초대 코드를 입력하세요">
      <form className="space-y-4" onSubmit={handleSubmit}>
        <Field className="animate-element animate-delay-300" id="code" name="code" label="초대 코드"
          placeholder="예: K7M2Q9XA" autoComplete="off" maxLength={16} required
          style={{ textTransform: 'uppercase', letterSpacing: '0.2em' }} />

        <FormError message={error?.message} details={error?.details} />

        <button type="submit" disabled={submitting} className="animate-element animate-delay-400 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
          {submitting ? '신청 중...' : '가입 신청'}
        </button>
      </form>
      <p className="animate-element animate-delay-500 text-center text-sm text-muted-foreground">
        <Link to="/stores" className="text-violet-500 hover:underline">내 일터로 돌아가기</Link>
      </p>
    </FormLayout>
  );
}
