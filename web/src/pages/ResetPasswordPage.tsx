import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { confirmPasswordReset } from '@/api/auth';
import { ApiError } from '@/api/client';
import { toErrorView, type ErrorView } from '@/api/errorMessage';
import { tokenStore } from '@/api/tokenStore';
import { FormError, FormLayout, PasswordField } from '@/components/ui/auth-shared';
import { currentUserStore } from '@/lib/currentUser';
import { clearResetToken, takeResetToken } from '@/lib/resetToken';

const INVALID_RESET_TOKEN = 'A004';

export default function ResetPasswordPage() {
  const navigate = useNavigate();
  // 첫 렌더 전에 토큰을 꺼내고 주소창에서 지운다. useEffect로 하면 첫 화면이 "링크 만료"로 잠깐 보인다
  const [token, setToken] = useState(() => takeResetToken());
  const [error, setError] = useState<ErrorView | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!token) return;
    const formData = new FormData(event.currentTarget);
    const newPassword = String(formData.get('newPassword') ?? '');

    if (newPassword !== formData.get('newPasswordConfirm')) {
      setError({ message: '비밀번호가 일치하지 않습니다.', details: [] });
      return;
    }
    setError(null);
    setSubmitting(true);

    try {
      await confirmPasswordReset(token, newPassword);
      clearResetToken();
      // 서버가 이 계정의 모든 Refresh Token을 지웠다. 이 브라우저에 남은 토큰도 정리한다
      tokenStore.clear();
      currentUserStore.clear();
      navigate('/login', { replace: true, state: { passwordReset: true } });
    } catch (e) {
      if (e instanceof ApiError && e.code === INVALID_RESET_TOKEN) {
        clearResetToken();
        setToken(null);
      } else {
        // 입력값 오류(토큰은 소비되지 않음)·요청 횟수 초과·네트워크 오류는 그대로 다시 시도할 수 있다
        setError(toErrorView(e));
      }
      setSubmitting(false);
    }
  };

  if (!token) {
    return (
      <FormLayout title="링크가 만료되었어요" description="비밀번호 재설정 링크가 만료되었거나 이미 사용되었어요. 재설정 메일을 다시 요청해 주세요.">
        <Link to="/forgot-password" className="animate-element animate-delay-300 block w-full rounded-2xl bg-primary py-4 text-center font-medium text-primary-foreground hover:bg-primary/90 transition-colors">
          재설정 메일 다시 요청하기
        </Link>
        <p className="animate-element animate-delay-400 text-center text-sm text-muted-foreground">
          <Link to="/login" className="text-violet-500 hover:underline">로그인으로 돌아가기</Link>
        </p>
      </FormLayout>
    );
  }

  return (
    <FormLayout title="비밀번호 재설정" description="새로 사용할 비밀번호를 입력하세요. 변경하면 모든 기기에서 로그아웃돼요.">
      <form className="space-y-4" onSubmit={handleSubmit}>
        <PasswordField className="animate-element animate-delay-300" id="newPassword" name="newPassword" label="새 비밀번호"
          placeholder="8자 이상 입력하세요" autoComplete="new-password" minLength={8} maxLength={64} required />
        <PasswordField className="animate-element animate-delay-400" id="newPasswordConfirm" name="newPasswordConfirm" label="새 비밀번호 확인"
          placeholder="비밀번호를 한 번 더 입력하세요" autoComplete="new-password" minLength={8} maxLength={64} required />

        <FormError message={error?.message} details={error?.details} />

        <button type="submit" disabled={submitting} className="animate-element animate-delay-500 w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60">
          {submitting ? '변경 중...' : '비밀번호 변경'}
        </button>
      </form>
    </FormLayout>
  );
}
