import { type ReactNode, useEffect, useState, useSyncExternalStore } from 'react';
import { Navigate, useLocation } from 'react-router';
import { currentUserStore } from '@/lib/currentUser';
import { emailGate } from '@/lib/emailGate';
import { verifyEmailPath } from '@/lib/nextPath';

// 이메일 인증을 마쳐야 서비스 화면에 들어간다 (가입 → 인증 → 이용). RequireAuth 안쪽에 둔다.
// 인증 전이면 인증 화면으로 보내고, 인증을 마치면 원래 가려던 주소(초대 코드 링크 등)로 돌아오게 ?next=를 붙인다
export function RequireVerifiedEmail({ children }: { children: ReactNode }) {
  const location = useLocation();
  const me = useSyncExternalStore(currentUserStore.subscribe, currentUserStore.get);
  const [loadFailed, setLoadFailed] = useState(false);

  useEffect(() => {
    if (me !== null) return;
    let ignore = false;
    currentUserStore.load().catch(() => {
      if (!ignore) setLoadFailed(true);
    });
    return () => {
      ignore = true;
    };
  }, [me]);

  switch (emailGate(me, loadFailed)) {
    case 'wait':
      return null;
    case 'verify':
      return <Navigate to={verifyEmailPath(location.pathname + location.search + location.hash)} replace />;
    case 'pass':
      return children;
  }
}
