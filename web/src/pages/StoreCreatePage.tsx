import React, { useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { ApiError } from '@/api/client';
import { EMAIL_NOT_VERIFIED, type ErrorView } from '@/api/errorMessage';
import { createStore, type StoreType } from '@/api/store';
import { Field, FormError, FormLayout } from '@/components/ui/auth-shared';
import { EmailVerificationRequired, VerifyEmailLink } from '@/components/ui/email-verification';
import { currentUserStore, useCurrentUser } from '@/lib/currentUser';
import { storeTypeFromParam, termsFor } from '@/lib/orgTerms';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 인증을 마치면 이 화면으로 돌아온다
const STORE_CREATE_PATH = '/stores/new';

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
  const me = useCurrentUser();
  const [searchParams] = useSearchParams();
  // 인증 화면에서 돌아왔을 때의 "이메일 인증이 완료되었어요." 안내
  const notice = (useLocation().state as { notice?: string } | null)?.notice;
  const [error, setError] = useState<ErrorView | null>(null);
  // 서버가 미인증(403 A008)으로 거절함: 화면에 들고 있던 사용자 정보가 오래됐을 때 등
  const [needsVerification, setNeedsVerification] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [type, setType] = useState<StoreType>(() => storeTypeFromParam(searchParams.get('for')));
  const terms = termsFor(type);
  // 매장 데이터를 가진 사장님 계정은 비밀번호를 잊어도 복구할 수 있어야 해서 이메일 인증이 필요하다.
  // 사용자 정보를 불러오기 전에는 막지 않는다 (서버가 최종 판단)
  const unverified = me?.emailVerified === false;

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    setError(null);
    setNeedsVerification(false);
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
      const notVerified = e instanceof ApiError && e.code === EMAIL_NOT_VERIFIED;
      setNeedsVerification(notVerified);
      // 들고 있던 사용자 정보가 오래됐다 → 다시 불러와 배너·안내도 맞춘다
      if (notVerified) void currentUserStore.refresh().catch(() => undefined);
      setSubmitting(false);
    }
  };

  return (
    <FormLayout title={`${terms.org} 만들기`} description={`${terms.org}을 등록하면 ${terms.owner}으로 시작해요`}>
      {unverified && <EmailVerificationRequired next={STORE_CREATE_PATH} />}
      {notice && !unverified && (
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

        <div className="flex items-start justify-between gap-3">
          <FormError message={error?.message} details={error?.details} />
          {needsVerification && <VerifyEmailLink next={STORE_CREATE_PATH} />}
        </div>

        <button type="submit" disabled={submitting || unverified} className="animate-element animate-delay-500 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
          {submitting ? '만드는 중...' : `${terms.org} 만들기`}
        </button>
      </form>
      <p className="animate-element animate-delay-600 text-center text-sm text-muted-foreground">
        <Link to="/stores" className="text-violet-500 hover:underline">내 일터로 돌아가기</Link>
      </p>
    </FormLayout>
  );
}
