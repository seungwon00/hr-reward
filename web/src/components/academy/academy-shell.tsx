import type { ReactNode } from 'react';
import { Navigate } from 'react-router';
import { FORBIDDEN_MESSAGE } from '@/api/errorMessage';
import type { MyStore } from '@/api/store';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell } from '@/components/ui/app-shell';
import { PageHeader } from '@/components/ui/page-header';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import type { Section } from '@/lib/storeNav';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useMyStore } from '@/lib/useMyStore';

/**
 * 학원 전용 화면 틀: 학원(ACADEMY)이 아니거나 권한이 없으면 매장 선택으로 돌려보낸다 (최종 판단은 서버).
 * require: manager = 원장·실장(MANAGER 이상), member = 승인된 구성원(강사 포함).
 * 공통 페이지 헤더(학원 이름은 작게, 화면 이름 + 한 줄 설명 + 주요 버튼 최대 1개)를 쓴다 (설계 ui-refresh 3.1).
 * 불러오는 중이면 스켈레톤, 불러오기 실패면 헤더 아래 오류 + 다시 시도 (3.7·3.8)
 */
export function AcademyShell({ storeId, current, title, require, wide = false, header, children }: {
  storeId: number;
  current: Section;
  title: string;
  require: 'manager' | 'member';
  wide?: boolean;
  /** 한 줄 설명과 주요 버튼(권한에 따라 다를 수 있어 학원 정보를 받는다) */
  header: { description: string; action?: (store: MyStore) => ReactNode };
  children: (store: MyStore) => ReactNode;
}) {
  const { store, error, retry } = useMyStore(storeId);

  if (error) return <ShellError title={title} error={error} onRetry={retry} wide={wide} />;
  if (store === undefined) return <ShellLoading wide={wide} />;
  const allowed = store !== null && store.type === 'ACADEMY'
    && (require === 'manager' ? canManageStore(store.role, store.status) : canUseWork(store.status));
  if (!allowed) return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;

  return (
    <AppShell title={store.name} nav={<StoreNav store={store} current={current} />}
      tabs={<StoreGroupTabs store={store} current={current} />} storeType={store.type} wide={wide}
      header={<PageHeader eyebrow={store.name} title={title} description={header.description} action={header.action?.(store)} />}>
      {children(store)}
    </AppShell>
  );
}
