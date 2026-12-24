import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { logout } from '@/api/auth';
import { getMyStores } from '@/api/store';
import { GuardianShell } from '@/components/guardian/guardian-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { useCurrentUser } from '@/lib/currentUser';

// 보호자 "내 정보": 계정 이름·이메일, 로그아웃(모든 기기 로그아웃은 위쪽 이름 메뉴), 소속된 곳이 있으면 "내 일터로"
export default function GuardianMePage() {
  const me = useCurrentUser();
  const navigate = useNavigate();
  const [hasStores, setHasStores] = useState(false);

  useEffect(() => {
    let ignore = false;
    getMyStores().then((stores) => !ignore && setHasStores(stores.length > 0)).catch(() => undefined);
    return () => {
      ignore = true;
    };
  }, []);

  return (
    <GuardianShell current="me" title="내 정보">
      <Section title="계정">
        <dl className="grid gap-x-4 gap-y-1 text-sm sm:grid-cols-[auto_1fr]">
          <dt className="text-muted-foreground">이름</dt>
          <dd>{me?.name ?? '-'}</dd>
          <dt className="text-muted-foreground">이메일</dt>
          <dd className="break-all">{me?.email ?? '-'}</dd>
        </dl>
      </Section>
      <div className="flex flex-wrap gap-2">
        {hasStores && <Link to="/stores" className={buttonStyles.secondary}>내 일터로</Link>}
        <button type="button" className={buttonStyles.secondary} onClick={() => {
          void logout().then(() => navigate('/login', { replace: true }));
        }}>
          로그아웃
        </button>
      </div>
    </GuardianShell>
  );
}
