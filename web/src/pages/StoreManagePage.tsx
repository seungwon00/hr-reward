import { useEffect, useState } from 'react';
import { Navigate, useParams } from 'react-router';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getMyStores, type MyStore } from '@/api/store';
import { AcademySettingsPanel } from '@/components/academy/academy-settings-panel';
import { KioskDevicesPanel } from '@/components/academy/kiosk-devices-panel';
import { AttendanceSettingsPanel } from '@/components/store/attendance-settings-panel';
import { InvitationPanel } from '@/components/store/invitation-panel';
import { MemberPanel } from '@/components/store/member-panel';
import { PaySettingsPanel } from '@/components/store/pay-settings-panel';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { canManageStore } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 매장 관리 (MANAGER 이상). 내 역할은 /me/stores에서 확인해 화면을 미리 막고,
// 그 사이 권한이 바뀌어도 각 API의 403(storeAuth)을 받으면 매장 선택 화면으로 돌아간다
export default function StoreManagePage() {
  const handleError = useApiErrorHandler();
  const storeId = Number(useParams().storeId);
  // undefined: 불러오는 중, null: 소속 아님
  const [store, setStore] = useState<MyStore | null | undefined>(undefined);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyStores()
      .then((stores) => !ignore && setStore(stores.find((s) => s.storeId === storeId) ?? null))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  if (error) {
    return <AppShell title="관리"><FormError message={error.message} details={error.details} /></AppShell>;
  }
  if (store === undefined) {
    return <AppShell title="관리"><p className="text-muted-foreground">불러오는 중...</p></AppShell>;
  }
  if (store === null || !canManageStore(store.role, store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  return (
    <AppShell
      title={store.name}
      nav={<StoreNav store={store} current="manage" />}
      tabs={<StoreGroupTabs store={store} current="manage" />}
      storeType={store.type}
    >
      {store.type === 'ACADEMY' && <KioskDevicesPanel storeId={storeId} />}
      <InvitationPanel storeId={storeId} />
      <MemberPanel storeId={storeId} myRole={store.role} />
      {store.role === 'OWNER' && <AttendanceSettingsPanel storeId={storeId} />}
      {store.role === 'OWNER' && <PaySettingsPanel storeId={storeId} />}
      {store.role === 'OWNER' && store.type === 'ACADEMY' && <AcademySettingsPanel storeId={storeId} />}
    </AppShell>
  );
}
