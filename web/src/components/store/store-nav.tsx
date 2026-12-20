import { Link } from 'react-router';
import { ChevronLeft } from 'lucide-react';
import type { MyStore } from '@/api/store';
import { RoleBadge } from '@/components/ui/app-shell';
import { BottomNav } from '@/components/ui/bottom-nav';
import { MenuNotice } from '@/components/ui/menu-notice';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { type NavItem, type NavTab, type Section, storeNav } from '@/lib/storeNav';

export type { Section } from '@/lib/storeNav';

/**
 * 매장 하위 화면 메뉴 (설계 ui-refresh 2장). 구성은 lib/storeNav 한 곳.
 * 768px 이상: 위쪽 한 줄 메뉴. 768px 미만: 위에는 "내 일터"·역할만, 메뉴는 화면 아래 탭.
 * 묶음 메뉴 안 화면의 페이지 탭은 StoreGroupTabs로 따로 그린다 (AppShell tabs 자리, 제목 아래)
 */
export function StoreNav({ store, current }: { store: MyStore; current: Section }) {
  const { items } = storeNav(store, current);
  // 배지(사장님/원장님)가 AppShell 밖에서 그려져도 이 조직의 용어를 쓰도록
  return (
    <OrgTermsProvider type={store.type}>
      <div className="flex flex-col gap-3 print:hidden">
        <div className="flex items-center gap-2">
          <Link to="/stores" className="flex items-center gap-0.5 text-sm text-muted-foreground hover:text-foreground">
            <ChevronLeft className="h-4 w-4" aria-hidden="true" /> 내 일터
          </Link>
          <nav aria-label={`${store.name} 메뉴`} className="hidden flex-wrap gap-1 md:flex">
            {items.map((item) => <TopLink key={item.key} storeId={store.storeId} item={item} />)}
          </nav>
          <span className="ml-auto md:ml-2"><RoleBadge role={store.role} /></span>
        </div>
        <MenuNotice />
      </div>
      <BottomNav storeId={store.storeId} storeName={store.name} items={items} />
    </OrgTermsProvider>
  );
}

function TopLink({ storeId, item }: { storeId: number; item: NavItem }) {
  return (
    <Link to={`/stores/${storeId}/${item.path}`} aria-current={item.current ? 'page' : undefined}
      className={`rounded-xl px-3 py-1.5 text-sm font-medium transition-colors ${item.current
        ? 'bg-accent-soft text-foreground' : 'text-muted-foreground hover:bg-foreground/5 hover:text-foreground'}`}>
      {item.label}
    </Link>
  );
}

/**
 * 묶음 메뉴(학원 "강사", 매장 매니저 "내 근무·명세서") 안 화면의 페이지 탭 (설계 ui-refresh 2.2).
 * 메뉴 줄이 아니라 이 화면의 탭이라 페이지 제목 아래(AppShell tabs 자리)에 밑줄 탭으로 그린다. 묶음 밖이면 아무것도 없다
 */
export function StoreGroupTabs({ store, current }: { store: MyStore; current: Section }) {
  const { items, tabs } = storeNav(store, current);
  const label = items.find((i) => i.tabs && i.current)?.label;
  if (!tabs || !label) return null;
  return <GroupTabs storeId={store.storeId} label={label} tabs={tabs} />;
}

function GroupTabs({ storeId, label, tabs }: { storeId: number; label: string; tabs: NavTab[] }) {
  return (
    <nav aria-label={`${label} 화면`} className="-mt-4 flex gap-4 overflow-x-auto border-b border-border text-sm print:hidden">
      {tabs.map((t) => (
        <Link key={t.key} to={`/stores/${storeId}/${t.path}`} aria-current={t.current ? 'page' : undefined}
          className={`shrink-0 border-b-2 px-1 pb-2 font-medium ${t.current
            ? 'border-accent-strong text-foreground' : 'border-transparent text-muted-foreground hover:text-foreground'}`}>
          {t.label}
        </Link>
      ))}
    </nav>
  );
}
