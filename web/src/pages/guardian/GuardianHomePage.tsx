import { useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router';
import { Plus } from 'lucide-react';
import { getChildren, type GuardianChild } from '@/api/guardian';
import type { ErrorView } from '@/api/errorMessage';
import { ChildCard } from '@/components/guardian/child-card';
import { GuardianShell } from '@/components/guardian/guardian-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { LoadingBlock } from '@/components/ui/skeleton';
import { GUARDIAN_LINK_PATH, unreadTotal } from '@/lib/guardian';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 보호자 홈: 연결된 자녀 카드 (이름·학원·오늘·포인트). 동의를 철회한 자녀는 "동의 철회됨 · 파기 예정"만, 상세 링크 없음
export default function GuardianHomePage() {
  const handleError = useApiErrorHandler();
  const notice = (useLocation().state as { notice?: string } | null)?.notice;
  const [children, setChildren] = useState<GuardianChild[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getChildren()
      .then((result) => !ignore && setChildren(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError]);

  const linkButton = (
    <Link to={GUARDIAN_LINK_PATH} className={`${buttonStyles.primarySmall} flex items-center gap-1.5`}>
      <Plus className="h-4 w-4" aria-hidden="true" /> 자녀 연결
    </Link>
  );

  return (
    <GuardianShell current="children" title="내 자녀" description="학원 출석과 출석 보상을 확인하세요."
      action={linkButton} unread={children ? unreadTotal(children) : undefined}>
      {notice && <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>}
      <FormError message={error?.message} details={error?.details} />
      {children === null && !error && <LoadingBlock lines={3} />}
      {children?.length === 0 && (
        <EmptyState title="연결된 자녀가 없어요" description="학원에서 받은 연결 코드를 입력하면 자녀의 출석과 포인트를 볼 수 있어요."
          action={linkButton} />
      )}
      <ul className="grid gap-3 sm:grid-cols-2">
        {children?.map((child) => <li key={child.studentId}><ChildCard child={child} /></li>)}
      </ul>
    </GuardianShell>
  );
}
