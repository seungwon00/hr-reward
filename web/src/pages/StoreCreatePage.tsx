import React, { useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import type { ErrorView } from '@/api/errorMessage';
import { createStore, type StoreType } from '@/api/store';
import { AppShell } from '@/components/ui/app-shell';
import { Field, FormError } from '@/components/ui/auth-shared';
import { PageHeader } from '@/components/ui/page-header';
import { storeTypeFromParam, termsFor } from '@/lib/orgTerms';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 빈 값은 보내지 않고, 숫자 필드는 하이픈을 뺀다
const optional = (value: FormDataEntryValue | null, digitsOnly = false) => {
  const text = String(value ?? '').trim();
  const normalized = digitsOnly ? text.replace(/-/g, '') : text;
  return normalized === '' ? undefined : normalized;
};

const TYPE_OPTIONS: { value: StoreType; label: string; description: string }[] = [
  { value: 'STORE', label: '알바 매장', description: '카페·식당·편의점처럼 직원이 교대로 일하는 곳' },
  { value: 'ACADEMY', label: '학원', description: '보습학원·공부방. 강사 근무와 급여를 관리해요' },
];

export default function StoreCreatePage() {
  const navigate = useNavigate();
  const handleError = useApiErrorHandler();
  const [searchParams] = useSearchParams();
  // 인증 화면에서 돌아왔을 때의 "이메일 인증이 완료되었어요." 안내
  const notice = (useLocation().state as { notice?: string } | null)?.notice;
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [type, setType] = useState<StoreType>(() => storeTypeFromParam(searchParams.get('for')));
  const terms = termsFor(type);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    setError(null);
    setSubmitting(true);
    try {
      const store = await createStore({
        name: String(formData.get('name') ?? '').trim(),
        type,
        businessNumber: optional(formData.get('businessNumber'), true),
        address: optional(formData.get('address')),
        phone: optional(formData.get('phone'), true),
      });
      navigate(`/stores/${store.storeId}/manage`, { replace: true });
    } catch (e) {
      setError(handleError(e));
      setSubmitting(false);
    }
  };

  return (
    // 공통 헤더(설계 3.1): 작은 머리말(내 일터로) + 화면 이름 + 한 줄 설명. 폼은 그대로
    <AppShell header={<PageHeader eyebrow={<Link to="/stores" className="text-violet-500 hover:underline">내 일터</Link>} title={`${terms.org} 만들기`}
      description={`${terms.org}을 등록하면 ${terms.owner}으로 시작해요.`} />}>
      <div className="flex w-full max-w-md flex-col gap-6">
        {notice && (
          <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>
        )}
        <form className="space-y-4" onSubmit={handleSubmit}>
          <fieldset className="animate-element animate-delay-200 space-y-2">
            <legend className="text-sm font-medium text-muted-foreground">어떤 곳인가요? <span className="font-normal">· 만든 뒤에는 바꿀 수 없어요</span></legend>
            <div className="grid gap-2 sm:grid-cols-2">
              {TYPE_OPTIONS.map((o) => (
                <label key={o.value} htmlFor={`store-type-${o.value}`}
                  className={`flex cursor-pointer flex-col gap-1 rounded-2xl border p-4 transition-colors ${
                    type === o.value ? 'border-violet-400 bg-violet-500/10' : 'border-border hover:border-violet-400/70'
                  }`}>
                  <span className="flex items-center gap-2 font-medium">
                    <input id={`store-type-${o.value}`} type="radio" name="type" value={o.value}
                      checked={type === o.value} onChange={() => setType(o.value)} className="accent-violet-600" />
                    {o.label}
                  </span>
                  <span className="text-xs text-muted-foreground">{o.description}</span>
                </label>
              ))}
            </div>
          </fieldset>
          <Field className="animate-element animate-delay-300" id="name" name="name" label={`${terms.org} 이름`}
            placeholder={type === 'ACADEMY' ? '예: 한빛 수학학원' : '예: 카페 한빛'} maxLength={100} required />
          <Field className="animate-element animate-delay-300" id="businessNumber" name="businessNumber" label="사업자번호 (선택)"
            placeholder="123-45-67890" inputMode="numeric" pattern="[0-9]{3}-?[0-9]{2}-?[0-9]{5}" title="숫자 10자리" />
          <Field className="animate-element animate-delay-400" id="address" name="address" label="주소 (선택)"
            placeholder={`${terms.org} 주소`} maxLength={255} />
          <Field className="animate-element animate-delay-400" id="phone" name="phone" type="tel" label={`${terms.org} 전화번호 (선택)`}
            placeholder="02-123-4567" pattern="[0-9\-]{8,13}" title="숫자와 하이픈만" />

          <FormError message={error?.message} details={error?.details} />

          <button type="submit" disabled={submitting} className="animate-element animate-delay-500 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
            {submitting ? '만드는 중...' : `${terms.org} 만들기`}
          </button>
        </form>
      </div>
    </AppShell>
  );
}
