import { type ReactNode, useEffect, useState, useSyncExternalStore } from 'react';
import { Navigate } from 'react-router';
import { currentUserStore } from '@/lib/currentUser';
import { studentGate } from '@/lib/emailGate';

// 학생 화면(/student)은 학생 계정만. 일반 계정은 내 일터로 보낸다 (서버도 /me/student는 학생 계정만 받는다). RequireAuth 안쪽에 둔다
export function RequireStudentAccount({ children }: { children: ReactNode }) {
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

  switch (studentGate(me, loadFailed)) {
    case 'wait':
      return null;
    case 'other':
      return <Navigate to="/stores" replace />;
    case 'pass':
      return children;
  }
}
