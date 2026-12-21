import { Navigate, useParams } from 'react-router';
import { FORBIDDEN_MESSAGE } from '@/api/errorMessage';
import { settingsSections } from '@/components/store/settings-sections';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell } from '@/components/ui/app-shell';
import { PageHeader } from '@/components/ui/page-header';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import { termsFor } from '@/lib/orgTerms';
import { canManageStore } from '@/lib/storeRole';
import { useMyStore } from '@/lib/useMyStore';

// 설정 (MANAGER 이상). 내 역할은 /me/stores에서 확인해 화면을 미리 막고,
// 그 사이 권한이 바뀌어도 각 API의 403(storeAuth)을 받으면 매장 선택 화면으로 돌아간다
export default function StoreManagePage() {
  const storeId = Number(useParams().storeId);
  const { store, error, retry } = useMyStore(storeId);

  if (error) return <ShellError title="설정" error={error} onRetry={retry} />;
  if (store === undefined) return <ShellLoading />;
  if (store === null || !canManageStore(store.role, store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  const terms = termsFor(store.type);
  const sections = settingsSections(store);
  const academy = store.type === 'ACADEMY';

  return (
    <AppShell
      title={store.name}
      nav={<StoreNav store={store} current="manage" />}
      tabs={<StoreGroupTabs store={store} current="manage" />}
      storeType={store.type}
      wide={academy}
      header={<PageHeader eyebrow={store.name} title="설정"
        description={`${terms.member} 초대·승인과 ${terms.org} 운영 설정을 바꿔요.`} />}
    >
      {academy ? (
        <div className="grid items-start gap-8 lg:grid-cols-[12rem_minmax(0,1fr)]">
          {/* 데스크톱만: 섹션 목차 (모바일은 섹션이 바로 이어진다) */}
          <nav aria-label="설정 목차" className="sticky top-6 hidden lg:block" data-testid="settings-toc">
            <ul className="flex flex-col gap-1 text-sm">
              {sections.map((s) => (
                <li key={s.id}>
                  <a href={`#${s.id}`} className="block rounded-xl px-3 py-1.5 text-muted-foreground hover:bg-foreground/5 hover:text-foreground">
                    {s.label}
                  </a>
                </li>
              ))}
            </ul>
          </nav>
          <div className="flex min-w-0 flex-col gap-6 md:gap-8">
            {sections.map((s) => <div key={s.id} id={s.id} className="scroll-mt-6" data-settings-section={s.id}>{s.node}</div>)}
          </div>
        </div>
      ) : sections.map((s) => <div key={s.id} id={s.id} data-settings-section={s.id}>{s.node}</div>)}
    </AppShell>
  );
}
