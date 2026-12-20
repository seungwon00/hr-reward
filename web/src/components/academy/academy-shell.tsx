import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { FORBIDDEN_MESSAGE } from '@/api/errorMessage';
import type { MyStore } from '@/api/store';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { PageHeader } from '@/components/ui/page-header';
import type { Section } from '@/lib/storeNav';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useMyStore } from '@/lib/useMyStore';

/**
 * 학원 전용 화면 틀: 학원(ACADEMY)이 아니거나 권한이 없으면 매장 선택으로 돌려보낸다 (최종 판단은 서버).
 * require: manager = 원장·실장(MANAGER 이상), member = 승인된 구성원(강사 포함).
 * header를 넘기면 공통 페이지 헤더(화면 이름 + 한 줄 설명, 학원 이름은 작게)를 쓴다 (설계 ui-refresh 3.1)
 */
export function AcademyShell({ storeId, current, title, require, wide = false, header, children }: {
  storeId: number;
  current: Section;
  title: string;
  require: 'manager' | 'member';
  wide?: boolean;
  header?: { description: string };
  children: (store: MyStore) => ReactNode;
}) {
  const { store, error } = useMyStore(storeId);

  if (error) return <AppShell title={title}><FormError message={error.message} details={error.details} /></AppShell>;
  if (store === undefined) return <AppShell title={title}><p className="text-muted-foreground">불러오는 중...</p></AppShell>;
  const allowed = store !== null && store.type === 'ACADEMY'
    && (require === 'manager' ? canManageStore(store.role, store.status) : canUseWork(store.status));
  if (!allowed) return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;

  return (
    <AppShell title={store.name} nav={<StoreNav store={store} current={current} />}
      tabs={<StoreGroupTabs store={store} current={current} />} storeType={store.type} wide={wide}
      header={header && <PageHeader eyebrow={store.name} title={title} description={header.description} />}>
      {children(store)}
    </AppShell>
  );
}
