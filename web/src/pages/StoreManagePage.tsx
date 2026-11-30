import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { isSessionExpired, toErrorView, type ErrorView } from '@/api/errorMessage';
import { getMyStores, type MyStore } from '@/api/store';
import { InvitationPanel } from '@/components/store/invitation-panel';
import { MemberPanel } from '@/components/store/member-panel';
import { AppShell, RoleBadge } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { canManageStore } from '@/lib/storeRole';

// 매장 관리 (MANAGER 이상). 내 역할은 /me/stores에서 확인한다. 서버도 storeAuth로 다시 검사한다
export default function StoreManagePage() {
  const navigate = useNavigate();
  const storeId = Number(useParams().storeId);
  // undefined: 불러오는 중, null: 소속 아님
  const [store, setStore] = useState<MyStore | null | undefined>(undefined);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyStores()
      .then((stores) => !ignore && setStore(stores.find((s) => s.storeId === storeId) ?? null))
      .catch((e: unknown) => {
        if (isSessionExpired(e)) navigate('/login', { replace: true });
        else if (!ignore) setError(toErrorView(e));
      });
    return () => {
      ignore = true;
    };
  }, [navigate, storeId]);

  if (error) {
    return <AppShell title="매장 관리"><FormError message={error.message} details={error.details} /></AppShell>;
  }
  if (store === undefined) {
    return <AppShell title="매장 관리"><p className="text-muted-foreground">불러오는 중...</p></AppShell>;
  }
  if (store === null || !canManageStore(store.role, store.status)) {
    return (
      <AppShell title="매장 관리">
        <p role="alert" className="text-muted-foreground">이 매장을 관리할 권한이 없어요.</p>
        <Link to="/stores" className="text-sm text-violet-500 hover:underline">매장 선택으로 돌아가기</Link>
      </AppShell>
    );
  }

  return (
    <AppShell
      title={store.name}
      description={
        <span className="flex items-center gap-2">
          <Link to="/stores" className="text-violet-500 hover:underline">매장 선택</Link>
          <span>·</span>
          매장 관리 <RoleBadge role={store.role} />
        </span>
      }
    >
      <InvitationPanel storeId={storeId} />
      <MemberPanel storeId={storeId} myRole={store.role} />
    </AppShell>
  );
}
