import React from 'react';
import { AuthHero, Field, FormError, PasswordField } from '@/components/ui/auth-shared';
import { BrandLogo } from '@/components/ui/brand-logo';
import type { Terms, TermsType } from '@/api/terms';
import { isAllChecked, TERMS_PAGE_PATH, type CheckedTerms } from '@/lib/termsAgreement';

const TERMS_ALL_ID = 'terms-all';
const termsCheckboxId = (type: TermsType) => `terms-${type}`;

interface TermsSectionProps {
  /** null이면 불러오는 중 */
  terms: Terms[] | null;
  termsError?: string | null;
  checked: CheckedTerms;
  onToggle: (type: TermsType) => void;
  onToggleAll: (on: boolean) => void;
  onRetryTerms?: () => void;
}

interface SignUpPageProps extends TermsSectionProps {
  title?: React.ReactNode;
  description?: React.ReactNode;
  errorMessage?: string | null;
  errorDetails?: string[];
  submitting?: boolean;
  /** 필수 약관을 모두 체크했을 때만 true */
  canSubmit?: boolean;
  onSignUp?: (event: React.FormEvent<HTMLFormElement>) => void;
  onSignIn?: () => void;
}

export const SignUpPage: React.FC<SignUpPageProps> = ({
  title = <span className="font-light text-foreground tracking-tighter">회원가입</span>,
  description = '계정을 만들고 매장·학원 관리를 시작하세요',
  errorMessage,
  errorDetails,
  submitting = false,
  canSubmit = true,
  onSignUp,
  onSignIn,
  ...termsProps
}) => (
  <div className="min-h-[100dvh] lg:h-[100dvh] flex flex-col lg:flex-row font-geist w-full">
    {/* 왼쪽: 회원가입 폼 */}
    <section className="flex-1 flex items-center justify-center p-8 lg:overflow-y-auto">
      <div className="w-full max-w-md">
        <div className="flex flex-col gap-6">
          <BrandLogo className="animate-element self-start" />
          <h1 className="animate-element animate-delay-100 text-4xl md:text-5xl font-semibold leading-tight">{title}</h1>
          <p className="animate-element animate-delay-200 text-muted-foreground">{description}</p>

          <form className="space-y-4" onSubmit={onSignUp}>
            <Field
              className="animate-element animate-delay-300"
              id="name" name="name" type="text" label="이름"
              placeholder="이름을 입력하세요" autoComplete="name" required
            />

            <Field
              className="animate-element animate-delay-300"
              id="email" name="email" type="email" label="이메일"
              placeholder="이메일 주소를 입력하세요" autoComplete="email" required
            />

            <Field
              className="animate-element animate-delay-400"
              id="phone" name="phone" type="tel" label="휴대폰 번호"
              placeholder="010-1234-5678" autoComplete="tel"              pattern="01[0-9]-?[0-9]{3,4}-?[0-9]{4}" title="예: 010-1234-5678" required
            />

            <PasswordField
              className="animate-element animate-delay-400"
              id="password" name="password" label="비밀번호"
              placeholder="8자 이상 입력하세요" autoComplete="new-password" minLength={8} required
            />

            <PasswordField
              className="animate-element animate-delay-500"
              id="passwordConfirm" name="passwordConfirm" label="비밀번호 확인"
              placeholder="비밀번호를 한 번 더 입력하세요" autoComplete="new-password" minLength={8} required
            />

            <TermsSection {...termsProps} />

            <FormError message={errorMessage} details={errorDetails} />

            <button type="submit" disabled={submitting || !canSubmit} className="animate-element animate-delay-600 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
              {submitting ? '가입 중...' : '회원가입'}
            </button>
          </form>

          {/* TODO: 카카오로 시작하기 버튼 자리 */}

          <p className="animate-element animate-delay-700 text-center text-sm text-muted-foreground">
            이미 계정이 있으신가요? <a href="#" onClick={(e) => { e.preventDefault(); onSignIn?.(); }} className="text-violet-500 hover:underline transition-colors">로그인</a>
          </p>
        </div>
      </div>
    </section>

    {/* 오른쪽: 서비스 소개 */}
    <AuthHero />
  </div>
);

// "전체 동의" + 약관별 체크박스와 "보기" 링크. 보기는 새 탭으로 열어 입력 중인 가입 폼을 유지한다.
// 체크박스마다 id를 두고 label htmlFor로 연결해 화면 읽기 프로그램이 "전체 동의", "(필수) 서비스 이용약관"으로
// 읽고, 글자를 눌러도 체크되게 한다
export const TermsSection = ({ terms, termsError, checked, onToggle, onToggleAll, onRetryTerms }: TermsSectionProps) => {
  if (termsError) {
    return (
      <div role="alert" className="animate-element animate-delay-500 rounded-2xl border border-border p-4 text-sm text-destructive">
        <p>{termsError}</p>
        <button type="button" onClick={onRetryTerms} className="mt-2 text-violet-500 hover:underline">약관 다시 불러오기</button>
      </div>
    );
  }
  if (terms === null) {
    return <p className="animate-element animate-delay-500 text-sm text-muted-foreground">약관을 불러오는 중...</p>;
  }
  return (
    <fieldset className="animate-element animate-delay-500 rounded-2xl border border-border p-4">
      <legend className="sr-only">약관 동의</legend>
      <div className="flex items-center gap-3 font-medium">
        <input type="checkbox" id={TERMS_ALL_ID} className="custom-checkbox" checked={isAllChecked(terms, checked)}
          onChange={(e) => onToggleAll(e.target.checked)} />
        <label htmlFor={TERMS_ALL_ID} className="cursor-pointer">전체 동의</label>
      </div>
      <ul className="mt-3 space-y-2 border-t border-border pt-3 text-sm">
        {terms.map((t) => {
          const id = termsCheckboxId(t.type);
          return (
            <li key={t.type} className="flex items-center justify-between gap-3">
              <div className="flex items-center gap-3">
                <input type="checkbox" id={id} className="custom-checkbox" name={id} checked={checked.has(t.type)}
                  onChange={() => onToggle(t.type)} />
                <label htmlFor={id} className="cursor-pointer">
                  <span className={t.required ? 'text-violet-600' : 'text-muted-foreground'}>{t.required ? '(필수)' : '(선택)'}</span>{' '}
                  {t.title}
                </label>
              </div>
              <a href={TERMS_PAGE_PATH[t.type]} target="_blank" rel="noopener noreferrer" aria-label={`${t.title} 보기 (새 탭)`}
                className="shrink-0 text-muted-foreground hover:text-violet-500 hover:underline">보기</a>
            </li>
          );
        })}
      </ul>
    </fieldset>
  );
};
