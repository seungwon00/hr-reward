import { Link } from 'react-router';
import { MailWarning } from 'lucide-react';
import type { Me } from '@/api/user';
import { buttonStyles } from '@/components/ui/button-styles';
import { verifyEmailPath } from '@/lib/nextPath';

// 이메일 미인증 사용자 안내 (설계 9장). 매장 만들기만 인증이 필요하고 나머지 기능은 그대로 쓸 수 있다

/** 인증 화면으로 가는 버튼. next가 있으면 인증을 마친 뒤 그 화면으로 돌아온다 */
export function VerifyEmailLink({ next, className = buttonStyles.primarySmall }: { next?: string; className?: string }) {
  return <Link to={verifyEmailPath(next)} className={className}>인증하기</Link>;
}

/** 로그인 이후 모든 화면(AppShell) 상단 배너. 사용자 정보를 불러오기 전이거나 인증됐으면 그리지 않는다 */
export function EmailVerificationBanner({ me, width }: { me: Me | null; width: string }) {
  if (!me || me.emailVerified) return null;
  return (
    <div role="status" className="border-b border-amber-500/20 bg-amber-500/10">
      <div className={`mx-auto flex ${width} flex-wrap items-center justify-between gap-3 px-6 py-3 text-sm text-amber-700`}>
        <span className="flex items-center gap-2">
          <MailWarning className="h-4 w-4 shrink-0" aria-hidden="true" />
          이메일 인증이 필요해요. 인증하면 매장이나 학원을 만들 수 있어요.
        </span>
        <VerifyEmailLink />
      </div>
    </div>
  );
}

/** 매장 만들기 화면 폼 위 안내 */
export function EmailVerificationRequired({ next }: { next: string }) {
  return (
    <div role="status" className="animate-element animate-delay-300 flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-700">
      <span>매장이나 학원을 만들려면 이메일 인증이 필요해요.</span>
      <VerifyEmailLink next={next} />
    </div>
  );
}
