import { useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { searchCoupons } from '@/api/coupon';
import { getExchangeItems, getStudentBalances } from '@/api/studentPoints';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ExchangeItemsPanel } from '@/components/academy/exchange-items-panel';
import { RewardRulesPanel } from '@/components/academy/reward-rules-panel';
import { StudentClosingPanel } from '@/components/academy/student-closing-panel';
import { StudentPointsPanel } from '@/components/academy/student-points-panel';
import { IssuedPanel } from '@/components/coupon/issued-panel';
import { PageTabs } from '@/components/ui/page-tabs';
import { Skeleton } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { useCurrentUser } from '@/lib/currentUser';
import { usePageTab } from '@/lib/usePageTab';
import { seoulToday } from '@/lib/schedule';

/** 포인트·쿠폰 탭 (?tab=). 쿠폰 사용 처리는 강사 → 쿠폰 화면에서도 계속 된다 (설계 D3) */
const POINTS_TABS = [
  { key: 'students', label: '학생 포인트' },
  { key: 'coupons', label: '쿠폰 사용 처리' },
  { key: 'items', label: '교환 상품' },
  { key: 'rules', label: '보상 규칙' },
  { key: 'closing', label: '월 마감' },
] as const;
type PointsTab = (typeof POINTS_TABS)[number]['key'];

// 포인트·쿠폰 (원장·실장): 학생 포인트·교환, 학생 교환 쿠폰 사용 처리, 교환 상품, 출석 보상 규칙, 학생 월 마감
export default function AcademyPointsPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="points" title="포인트·쿠폰" require="manager"
      header={{ description: '출석 포인트를 쌓고, 학생이 바꾼 쿠폰을 코드로 사용 처리해요.' }}>
      {() => <Points storeId={storeId} />}
    </AcademyShell>
  );
}

function Points({ storeId }: { storeId: number }) {
  const me = useCurrentUser();
  const [tab, setTab] = usePageTab(POINTS_TABS);
  // 탭에서 무언가 바꾸면 위 숫자도 다시 센다
  const [version, setVersion] = useState(0);
  const select = (key: PointsTab) => {
    setTab(key);
    setVersion((v) => v + 1);
  };

  return (
    <>
      <PointsSummary storeId={storeId} version={version} />
      <PageTabs label="포인트·쿠폰" tabs={POINTS_TABS} current={tab} onSelect={select}>
        {tab === 'students' && <StudentPointsPanel storeId={storeId} />}
        {tab === 'coupons' && (
          <IssuedPanel storeId={storeId} myUserId={me?.userId ?? null} tabs={null} refreshKey={version}
            recipient="STUDENT" title="학생 교환 쿠폰" />
        )}
        {tab === 'items' && <ExchangeItemsPanel storeId={storeId} couponsHref={`/stores/${storeId}/coupons`} />}
        {tab === 'rules' && <RewardRulesPanel storeId={storeId} />}
        {tab === 'closing' && <StudentClosingPanel storeId={storeId} today={seoulToday()} />}
      </PageTabs>
    </>
  );
}

/**
 * 위쪽 숫자 요약 (설계 ui-refresh 9장, 있는 API로): 학생 수 / 사용 대기 쿠폰(학생 교환 쿠폰 중 사용 가능) / 켜진 교환 상품.
 * 하나가 실패해도 화면은 쓸 수 있게 그 숫자만 "—"
 */
function PointsSummary({ storeId, version }: { storeId: number; version: number }) {
  const [counts, setCounts] = useState<{ students: number | null; waiting: number | null; items: number | null } | null>(null);

  useEffect(() => {
    let ignore = false;
    const count = <T,>(request: Promise<T>, pick: (value: T) => number) => request.then(pick).catch(() => null);
    Promise.all([
      count(getStudentBalances(storeId), (list) => list.length),
      count(searchCoupons(storeId, { status: 'AVAILABLE', recipient: 'STUDENT', size: 1 }), (page) => page.totalElements),
      count(getExchangeItems(storeId), (list) => list.filter((i) => i.available).length),
    ]).then(([students, waiting, items]) => !ignore && setCounts({ students, waiting, items }));
    return () => {
      ignore = true;
    };
  }, [storeId, version]);

  if (!counts) {
    return (
      <div aria-busy="true" className="grid grid-cols-2 gap-2 sm:grid-cols-4">
        <span className="sr-only">불러오는 중</span>
        {[0, 1, 2].map((i) => <Skeleton key={i} className="h-20 w-full" />)}
      </div>
    );
  }
  return (
    <StatRow label="포인트·쿠폰 요약">
      <Stat label="학생" value={counts.students ?? '—'} unit={counts.students === null ? undefined : '명'} />
      <Stat label="사용 대기 쿠폰" value={counts.waiting ?? '—'} unit={counts.waiting === null ? undefined : '장'} tone="accent" />
      <Stat label="켜진 교환 상품" value={counts.items ?? '—'} unit={counts.items === null ? undefined : '개'} />
    </StatRow>
  );
}
