import { useState } from 'react';
import { Navigate, useParams } from 'react-router';
import { FORBIDDEN_MESSAGE } from '@/api/errorMessage';
import { IssuePanel } from '@/components/coupon/issue-panel';
import { IssuedPanel } from '@/components/coupon/issued-panel';
import { MyCoupons } from '@/components/coupon/my-coupons';
import { RewardRulePanel } from '@/components/coupon/reward-rule-panel';
import { TemplatePanel } from '@/components/coupon/template-panel';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { useCurrentUser } from '@/lib/currentUser';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useMyStore } from '@/lib/useMyStore';

type Tab = 'issued' | 'issue' | 'templates' | 'rules' | 'mine';

// 쿠폰: 관리자는 지급 내역·쿠폰 지급·쿠폰 종류·보상 규칙(+ 매니저는 내 쿠폰), 직원은 내 쿠폰만
export default function CouponPage() {
  const storeId = Number(useParams().storeId);
  const { store, error } = useMyStore(storeId);
  const me = useCurrentUser();
  const [tab, setTab] = useState<Tab>('issued');
  const [version, setVersion] = useState(0);

  if (error) {
    return <AppShell title="쿠폰"><FormError message={error.message} details={error.details} /></AppShell>;
  }
  if (store === undefined) {
    return <AppShell title="쿠폰"><p className="text-muted-foreground">불러오는 중...</p></AppShell>;
  }
  if (store === null || !canUseWork(store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  const shell = (children: React.ReactNode) => (
    <AppShell title={store.name} nav={<StoreNav store={store} current="coupons" />}
      tabs={<StoreGroupTabs store={store} current="coupons" />} storeType={store.type} wide>{children}</AppShell>
  );

  if (!canManageStore(store.role, store.status)) {
    return shell(<MyCoupons storeId={storeId} />);
  }

  // 사장님은 쿠폰을 받지 않으므로 내 쿠폰 탭이 없다
  const tabs: { key: Tab; label: string }[] = [
    { key: 'issued', label: '지급 내역' },
    { key: 'issue', label: '쿠폰 지급' },
    { key: 'templates', label: '쿠폰 종류' },
    { key: 'rules', label: '보상 규칙' },
    ...(store.role === 'MANAGER' ? [{ key: 'mine' as const, label: '내 쿠폰' }] : []),
  ];
  const tabBar = (
    <div role="tablist" className="flex flex-wrap gap-1 rounded-2xl bg-foreground/5 p-1">
      {tabs.map(({ key, label }) => (
        <button key={key} type="button" role="tab" aria-selected={tab === key} onClick={() => setTab(key)}
          className={`rounded-xl px-4 py-1.5 text-sm font-medium transition-colors ${
            tab === key ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
          }`}>
          {label}
        </button>
      ))}
    </div>
  );

  return shell(
    <>
      {tab === 'issued' && <IssuedPanel storeId={storeId} myUserId={me?.userId ?? null} tabs={tabBar} refreshKey={version} />}
      {tab === 'issue' && <IssuePanel storeId={storeId} tabs={tabBar} onIssued={() => setVersion((v) => v + 1)} />}
      {tab === 'templates' && <TemplatePanel storeId={storeId} tabs={tabBar} />}
      {tab === 'rules' && <RewardRulePanel storeId={storeId} isOwner={store.role === 'OWNER'} tabs={tabBar} />}
      {tab === 'mine' && <MyCoupons storeId={storeId} extraTabs={tabBar} />}
    </>,
  );
}
