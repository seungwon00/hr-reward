import React from 'react';
import { AuthHero, Field, FormError, PasswordField } from '@/components/ui/auth-shared';
import { BrandLogo } from '@/components/ui/brand-logo';

interface SignInPageProps {
  title?: React.ReactNode;
  description?: React.ReactNode;
  notice?: string | null;
  errorMessage?: string | null;
  errorDetails?: string[];
  submitting?: boolean;
  onSignIn?: (event: React.FormEvent<HTMLFormElement>) => void;
  onResetPassword?: () => void;
  onCreateAccount?: () => void;
  onStudentSignUp?: () => void;
}

export const SignInPage: React.FC<SignInPageProps> = ({
  title = <span className="font-light text-foreground tracking-tighter">로그인</span>,
  description = '계정에 로그인하고 오늘의 근무를 시작하세요',
  notice,
  errorMessage,
  errorDetails,
  submitting = false,
  onSignIn,
  onResetPassword,
  onCreateAccount,
  onStudentSignUp,
}) => (
  <div className="min-h-[100dvh] lg:h-[100dvh] flex flex-col lg:flex-row font-geist w-full">
    {/* 왼쪽: 로그인 폼 */}
    <section className="flex-1 flex items-center justify-center p-8">
      <div className="w-full max-w-md">
        <div className="flex flex-col gap-6">
          <BrandLogo className="animate-element self-start" />
          <h1 className="animate-element animate-delay-100 text-4xl md:text-5xl font-semibold leading-tight">{title}</h1>
          <p className="animate-element animate-delay-200 text-muted-foreground">{description}</p>

          {notice && (
            <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>
          )}

          <form className="space-y-5" onSubmit={onSignIn}>
            {/* 학생 계정은 이메일 대신 아이디로 로그인한다 (@가 없으면 아이디). type="email"이면 브라우저가 아이디를 막는다 */}
            <Field
              className="animate-element animate-delay-300"
              id="email" name="email" type="text" label="이메일 또는 아이디"
              placeholder="이메일 주소 또는 학생 계정 아이디" autoComplete="username"
              autoCapitalize="none" spellCheck={false} required
            />

            <PasswordField
              className="animate-element animate-delay-400"
              id="password" name="password" label="비밀번호"
              placeholder="비밀번호를 입력하세요" autoComplete="current-password" required
            />

            <div className="animate-element animate-delay-500 flex items-center justify-between text-sm">
              {/* id·htmlFor로 연결해 화면 읽기 프로그램이 "on"이 아니라 "로그인 유지"로 읽는다 */}
              <div className="flex items-center gap-3">
                <input id="remember-me" type="checkbox" name="rememberMe" className="custom-checkbox" />
                <label htmlFor="remember-me" className="cursor-pointer text-foreground/90">로그인 유지</label>
              </div>
              <a href="#" onClick={(e) => { e.preventDefault(); onResetPassword?.(); }} className="hover:underline text-violet-500 transition-colors">비밀번호 찾기</a>
            </div>

            <FormError message={errorMessage} details={errorDetails} />

            <button type="submit" disabled={submitting} className="animate-element animate-delay-600 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
              {submitting ? '로그인 중...' : '로그인'}
            </button>
          </form>

          {/* TODO: 카카오 로그인 버튼 자리 (구분선 "또는" + 카카오 로그인 버튼, animate-delay-700/800) */}

          <p className="animate-element animate-delay-700 text-center text-sm text-muted-foreground">
            아직 계정이 없으신가요? <a href="#" onClick={(e) => { e.preventDefault(); onCreateAccount?.(); }} className="text-violet-500 hover:underline transition-colors">회원가입</a>
          </p>
          <p className="animate-element animate-delay-700 text-center text-sm text-muted-foreground">
            학원에서 코드를 받았나요? <a href="/student-signup" onClick={(e) => { e.preventDefault(); onStudentSignUp?.(); }} className="text-violet-500 hover:underline transition-colors">학생 계정 만들기 (만 14세 이상)</a>
          </p>
        </div>
      </div>
    </section>

    {/* 오른쪽: 서비스 소개 */}
    <AuthHero />
  </div>
);
