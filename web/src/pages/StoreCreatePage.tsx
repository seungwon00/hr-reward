import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { isSessionExpired, toErrorView, type ErrorView } from '@/api/errorMessage';
import { createStore } from '@/api/store';
import { Field, FormError, FormLayout } from '@/components/ui/auth-shared';

// 빈 값은 보내지 않고, 숫자 필드는 하이픈을 뺀다
const optional = (value: FormDataEntryValue | null, digitsOnly = false) => {
  const text = String(value ?? '').trim();
  const normalized = digitsOnly ? text.replace(/-/g, '') : text;
  return normalized === '' ? undefined : normalized;
};

export default function StoreCreatePage() {
  const navigate = useNavigate();
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    setError(null);
    setSubmitting(true);
    try {
      const store = await createStore({
        name: String(formData.get('name') ?? '').trim(),
        businessNumber: optional(formData.get('businessNumber'), true),
        address: optional(formData.get('address')),
        phone: optional(formData.get('phone'), true),
      });
      navigate(`/stores/${store.storeId}/manage`, { replace: true });
    } catch (e) {
      if (isSessionExpired(e)) return navigate('/login', { replace: true });
      setError(toErrorView(e));
      setSubmitting(false);
    }
  };

  return (
    <FormLayout title="매장 만들기" description="매장을 등록하면 사장님으로 시작해요">
      <form className="space-y-4" onSubmit={handleSubmit}>
        <Field className="animate-element animate-delay-300" id="name" name="name" label="매장 이름"
          placeholder="예: 카페 한빛" maxLength={100} required />
        <Field className="animate-element animate-delay-300" id="businessNumber" name="businessNumber" label="사업자번호 (선택)"
          placeholder="123-45-67890" inputMode="numeric" pattern="[0-9]{3}-?[0-9]{2}-?[0-9]{5}" title="숫자 10자리" />
        <Field className="animate-element animate-delay-400" id="address" name="address" label="주소 (선택)"
          placeholder="매장 주소" maxLength={255} />
        <Field className="animate-element animate-delay-400" id="phone" name="phone" type="tel" label="매장 전화번호 (선택)"
          placeholder="02-123-4567" pattern="[0-9\-]{8,13}" title="숫자와 하이픈만" />

        <FormError message={error?.message} details={error?.details} />

        <button type="submit" disabled={submitting} className="animate-element animate-delay-500 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
          {submitting ? '만드는 중...' : '매장 만들기'}
        </button>
      </form>
      <p className="animate-element animate-delay-600 text-center text-sm text-muted-foreground">
        <Link to="/stores" className="text-violet-500 hover:underline">매장 선택으로 돌아가기</Link>
      </p>
    </FormLayout>
  );
}
