import { Link } from 'react-router';
import type { MyStore } from '@/api/store';
import { RoleBadge } from '@/components/ui/app-shell';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { type NavItem, type Section, storeNav } from '@/lib/storeNav';

export type { Section } from '@/lib/storeNav';

// 매장 하위 화면 상단 이동 링크. 메뉴 구성은 lib/storeNav (매장/학원, 역할별)
export function StoreNav({ store, current }: { store: MyStore; current: Section }) {
  const { primary, secondary } = storeNav(store, current);
  // 배지(사장님/원장님)가 AppShell 밖에서 그려져도 이 조직의 용어를 쓰도록
  return (
    <OrgTermsProvider type={store.type}>
      <span className="flex flex-col gap-2">
        <span className="flex flex-wrap items-center gap-2">
          <Link to="/stores" className="text-violet-500 hover:underline">내 일터</Link>
          {primary.map((n) => (
            <span key={n.key} className="flex items-center gap-2">
              <span>·</span>
              <NavLink storeId={store.storeId} item={n} />
            </span>
          ))}
          <RoleBadge role={store.role} />
        </span>
        {secondary && (
          <nav aria-label="강사 관리 메뉴" className="flex w-fit flex-wrap gap-1 rounded-2xl bg-foreground/5 p-1 text-sm">
            {secondary.map((n) => (
              n.current ? (
                <span key={n.key} aria-current="page" className="rounded-xl bg-background px-3 py-1 font-medium text-foreground shadow-sm">
                  {n.label}
                </span>
              ) : (
                <Link key={n.key} to={`/stores/${store.storeId}/${n.path}`}
                  className="rounded-xl px-3 py-1 text-muted-foreground hover:text-foreground">
                  {n.label}
                </Link>
              )
            ))}
          </nav>
        )}
      </span>
    </OrgTermsProvider>
  );
}

function NavLink({ storeId, item }: { storeId: number; item: NavItem }) {
  // 하위 탭이 있는 묶음 메뉴(강사 관리)는 지금 그 안에 있어도 첫 탭으로 가는 링크로 둔다
  if (item.current && item.key !== 'staff') {
    return <span aria-current="page" className="font-medium text-foreground">{item.label}</span>;
  }
  return (
    <Link to={`/stores/${storeId}/${item.path}`}
      className={item.current ? 'font-medium text-foreground underline underline-offset-4' : 'text-violet-500 hover:underline'}>
      {item.label}
    </Link>
  );
}
