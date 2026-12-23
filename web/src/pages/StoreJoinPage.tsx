import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import type { ErrorView } from '@/api/errorMessage';
import { joinStore } from '@/api/store';
import { AppShell } from '@/components/ui/app-shell';
import { Field, FormError } from '@/components/ui/auth-shared';
import { PageHeader } from '@/components/ui/page-header';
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
    // 공통 헤더(설계 3.1) + 가입 뒤 "승인 대기" 안내 (설계 1.5: 안내가 약했음). 폼 동작은 그대로
    <AppShell header={<PageHeader eyebrow={<Link to="/stores" className="text-violet-500 hover:underline">내 일터</Link>} title="초대 코드로 가입하기"
      description="초대해 준 분께 받은 8자리 초대 코드를 입력하세요." />}>
      <div className="flex w-full max-w-md flex-col gap-6">
        <p data-testid="join-pending-notice" className="rounded-2xl bg-foreground/5 px-4 py-3 text-sm text-muted-foreground">
          가입 신청을 하면 사장님(원장님)이 승인할 때까지 내 일터에 <span className="font-medium text-foreground">승인 대기</span>로 보여요.
          승인되면 바로 들어갈 수 있어요.
        </p>
        <form className="space-y-4" onSubmit={handleSubmit}>
          <Field className="animate-element animate-delay-300" id="code" name="code" label="초대 코드"
            placeholder="예: K7M2Q9XA" autoComplete="off" maxLength={16} required
            style={{ textTransform: 'uppercase', letterSpacing: '0.2em' }} />

          <FormError message={error?.message} details={error?.details} />

          <button type="submit" disabled={submitting} className="animate-element animate-delay-400 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
            {submitting ? '신청 중...' : '가입 신청'}
          </button>
        </form>
      </div>
    </AppShell>
  );
}
