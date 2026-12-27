import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getMyStatements, getStoreStatements, type PayStatementSummary } from '@/api/payroll';
import { LaborCostPanel } from '@/components/payroll/labor-cost-panel';
import { StatementList } from '@/components/payroll/statement-list';
import { WagePanel } from '@/components/payroll/wage-panel';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { EmptyReceipt } from '@/components/illustrations/empty-receipt';
import { AppShell } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { PageHeader } from '@/components/ui/page-header';
import { PageTabs } from '@/components/ui/page-tabs';
import { Section } from '@/components/ui/section';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import { LoadingBlock } from '@/components/ui/skeleton';
import { addMonths, monthLabel, monthOf } from '@/lib/calendar';
import { seoulToday } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import type { PageTab } from '@/lib/usePageTab';
import { usePayrollAccess } from '@/lib/usePayrollAccess';
import type { OrgTerms } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

type Tab = 'labor' | 'wages' | 'statements';

const tabsFor = (terms: OrgTerms): PageTab<Tab>[] => [
  { key: 'labor', label: '인건비' },
  { key: 'wages', label: `시급·${terms.member} 설정` },
  { key: 'statements', label: '명세서' },
];

/**
 * 급여. 사장님: 인건비 표 · 시급·직원 설정 · 명세서(월별 전 직원).
 * 직원·매니저: 내 명세서. 퇴사한 매장: 내 명세서만 (읽기 전용)
 */
export default function PayrollPage() {
  const storeId = Number(useParams().storeId);
  const { access, error } = usePayrollAccess(storeId);

  if (error) return <ShellError title="급여" error={error} />;
  if (access.kind === 'loading') return <ShellLoading />;
  if (access.kind === 'none') return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;

  if (access.kind === 'former') {
    return (
      <AppShell storeType={access.storeType} header={<PageHeader eyebrow={<span className="flex gap-2"><Link to="/stores" className="text-violet-500 hover:underline">내 일터</Link><span>· {access.storeName} (퇴사한 곳)</span></span>}
        title="내 명세서" description="지난 임금명세서를 볼 수 있어요." />}>
        <MyStatementsPanel storeId={storeId} />
      </AppShell>
    );
  }
  return (
    <AppShell title={access.storeName} nav={<StoreNav store={access.store} current="payroll" />}
      tabs={<StoreGroupTabs store={access.store} current="payroll" />} wide={access.kind === 'owner'}
      storeType={access.store.type}
      header={access.kind === 'owner'
        ? <PageHeader eyebrow={access.storeName} title="급여" description="인건비를 확인하고 시급을 정해 임금명세서를 만들어요." />
        : <PageHeader eyebrow={access.storeName} title="내 명세서" description="매달 받은 임금명세서를 봐요." />}>
      {access.kind === 'owner' ? <OwnerPayroll storeId={storeId} /> : <MyStatementsPanel storeId={storeId} />}
    </AppShell>
  );
}

function OwnerPayroll({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  // 탭 상태는 지금처럼 주소에 남기지 않는다 (이번 범위: 출퇴근·쿠폰만 ?tab=)
  const [tab, setTab] = useState<Tab>('labor');
  const tabs = tabsFor(terms);
  return (
    <PageTabs label="급여 화면" tabs={tabs} current={tab} onSelect={setTab}>
      <Section title={tabs.find((t) => t.key === tab)!.label}>
        {tab === 'labor' && <LaborCostPanel storeId={storeId} />}
        {tab === 'wages' && <WagePanel storeId={storeId} />}
        {tab === 'statements' && <StoreStatements storeId={storeId} />}
      </Section>
    </PageTabs>
  );
}

// 사장님: 월별 전 직원 명세서 (마감하면 만들어진다). 기본 월은 지난달
function StoreStatements({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [month, setMonth] = useState(() => addMonths(monthOf(seoulToday()), -1));
  const [statements, setStatements] = useState<PayStatementSummary[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getStoreStatements(storeId, month)
      .then((r) => !ignore && setStatements(r))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, month]);

  const moveTo = (target: string) => {
    setStatements(null);
    setError(null);
    setMonth(target);
  };

  return (
    <div className="flex flex-col gap-3">
      <div className="flex items-center gap-2">
        <button type="button" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, -1))}>이전 달</button>
        <span className="min-w-24 text-center text-sm font-semibold">{monthLabel(month)}</span>
        <button type="button" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, 1))}>다음 달</button>
      </div>
      <FormError message={error?.message} details={error?.details} />
      {statements === null
        ? <LoadingBlock />
        : <StatementList storeId={storeId} statements={statements} showMember
            emptyText={`이 달 명세서가 없어요. 근태 마감을 하면 시급을 정한 ${terms.member}의 명세서가 만들어져요.`} />}
    </div>
  );
}

// 본인 명세서 (직원·매니저·퇴사자). 예상 급여 공개 설정과 무관하게 보인다
function MyStatementsPanel({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [statements, setStatements] = useState<PayStatementSummary[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyStatements(storeId)
      .then((r) => !ignore && setStatements(r))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  return (
    <Section title="내 임금명세서">
      <div className="flex flex-col gap-3">
        <FormError message={error?.message} details={error?.details} />
        {statements === null && <LoadingBlock />}
        {statements?.length === 0 && (
          // 직원·매니저가 할 수 있는 일이 없어 버튼 없이 안내만 (명세서는 사장님·원장님의 월 마감으로 만들어진다)
          <EmptyState illustration={EmptyReceipt} title="아직 받은 명세서가 없어요"
            description={`급여가 확정되면 여기에 모여요. ${terms.owner}이 월 근태를 마감하면 만들어져요.`} />
        )}
        {statements && statements.length > 0 && (
          <StatementList storeId={storeId} statements={statements} showMember={false} emptyText="" />
        )}
      </div>
    </Section>
  );
}
