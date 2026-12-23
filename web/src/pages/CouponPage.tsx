import { useState } from 'react';
import { Navigate, useParams } from 'react-router';
import { FORBIDDEN_MESSAGE } from '@/api/errorMessage';
import type { StoreRole } from '@/api/store';
import { IssuePanel } from '@/components/coupon/issue-panel';
import { IssuedPanel } from '@/components/coupon/issued-panel';
import { MyCoupons } from '@/components/coupon/my-coupons';
import { RewardRulePanel } from '@/components/coupon/reward-rule-panel';
import { TemplatePanel } from '@/components/coupon/template-panel';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell } from '@/components/ui/app-shell';
import { PageHeader } from '@/components/ui/page-header';
import { PageTabs } from '@/components/ui/page-tabs';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import { useCurrentUser } from '@/lib/currentUser';
import { termsFor } from '@/lib/orgTerms';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useMyStore } from '@/lib/useMyStore';
import { usePageTab, type PageTab } from '@/lib/usePageTab';

type Tab = 'issued' | 'issue' | 'templates' | 'rules' | 'mine';

/**
 * 관리자 탭 (설계 2.2 순서): 사용 처리(코드 입력 + 지급 내역) / 지급 / 쿠폰 종류 / 보상 규칙 / (매니저) 내 쿠폰.
 * 사장님은 쿠폰을 받지 않으므로 내 쿠폰 탭이 없다. 주소 ?tab=에 남고, 모르는 값이나 이 역할에 없는 탭이면 첫 탭
 */
const tabsFor = (role: StoreRole): PageTab<Tab>[] => [
  { key: 'issued', label: '사용 처리' },
  { key: 'issue', label: '지급' },
  { key: 'templates', label: '쿠폰 종류' },
  { key: 'rules', label: '보상 규칙' },
  ...(role === 'MANAGER' ? [{ key: 'mine' as const, label: '내 쿠폰' }] : []),
];

// 쿠폰: 관리자는 사용 처리·지급·쿠폰 종류·보상 규칙(+ 매니저는 내 쿠폰), 직원은 내 쿠폰만
export default function CouponPage() {
  const storeId = Number(useParams().storeId);
  const { store, error, retry } = useMyStore(storeId);
  const me = useCurrentUser();
  const [tab, setTab] = usePageTab(tabsFor(store?.role ?? 'OWNER'));
  const [version, setVersion] = useState(0);

  if (error) return <ShellError title="쿠폰" error={error} onRetry={retry} wide />;
  if (store === undefined) return <ShellLoading wide />;
  if (store === null || !canUseWork(store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  const terms = termsFor(store.type);
  const manager = canManageStore(store.role, store.status);
  const shell = (children: React.ReactNode) => (
    <AppShell title={store.name} nav={<StoreNav store={store} current="coupons" />}
      tabs={<StoreGroupTabs store={store} current="coupons" />} storeType={store.type} wide
      header={manager
        ? <PageHeader eyebrow={store.name} title="쿠폰" description={`${terms.member}에게 주는 쿠폰을 지급하고, 받은 쿠폰 코드를 사용 처리해요.`} />
        : <PageHeader eyebrow={store.name} title="내 쿠폰" description={`받은 쿠폰을 ${terms.org}에서 보여 주고 써요.`} />}>
      {children}
    </AppShell>
  );

  // 직원: 내 쿠폰함만 (상태 탭은 주소에 남기지 않는다)
  if (!manager) {
    return shell(<MyCoupons storeId={storeId} />);
  }

  return shell(
    <PageTabs label="쿠폰 화면" tabs={tabsFor(store.role)} current={tab} onSelect={setTab}>
      {tab === 'issued' && <IssuedPanel storeId={storeId} myUserId={me?.userId ?? null} refreshKey={version} title="사용 처리 · 지급 내역" />}
      {tab === 'issue' && <IssuePanel storeId={storeId} onIssued={() => setVersion((v) => v + 1)} />}
      {tab === 'templates' && <TemplatePanel storeId={storeId} />}
      {tab === 'rules' && <RewardRulePanel storeId={storeId} isOwner={store.role === 'OWNER'} />}
      {tab === 'mine' && <MyCoupons storeId={storeId} />}
    </PageTabs>,
  );
}
