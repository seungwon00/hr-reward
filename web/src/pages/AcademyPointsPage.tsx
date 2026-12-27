import { useEffect, useState } from 'react';
import { useParams } from 'react-router';
import { searchCoupons } from '@/api/coupon';
import type { MyStore } from '@/api/store';
import { getExchangeItems, getRewardRules, getStudentBalances } from '@/api/studentPoints';
import { AcademyShell } from '@/components/academy/academy-shell';
import { ExchangeItemsPanel } from '@/components/academy/exchange-items-panel';
import { PointsFlowGuide } from '@/components/academy/points-flow-guide';
import { RewardRulesPanel } from '@/components/academy/reward-rules-panel';
import { StudentClosingPanel } from '@/components/academy/student-closing-panel';
import { StudentPointsPanel } from '@/components/academy/student-points-panel';
import { IssuedPanel } from '@/components/coupon/issued-panel';
import { PageTabs } from '@/components/ui/page-tabs';
import { Skeleton } from '@/components/ui/skeleton';
import { useCurrentUser } from '@/lib/currentUser';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { canManageStore } from '@/lib/storeRole';
import { usePageTab } from '@/lib/usePageTab';
import { seoulToday } from '@/lib/schedule';

/**
 * 포인트·쿠폰 탭 (?tab=). 매일 쓰는 것(쿠폰 사용 처리 → 학생 포인트) 먼저, 처음 한 번 정하는 설정(포인트 규칙 → 교환 상품 → 월 마감)은 뒤에.
 * 탭 키는 예전 그대로라 ?tab=students|coupons|items|rules|closing 링크가 계속 열린다 (첫 탭만 주소에 ?tab=가 없다).
 * 쿠폰 사용 처리는 강사 → 쿠폰 화면에서도 계속 된다 (설계 D3)
 */
const POINTS_TABS = [
  { key: 'coupons', label: '쿠폰 사용 처리' },
  { key: 'students', label: '학생 포인트' },
  { key: 'rules', label: ACADEMY_WORDS.pointRule },
  { key: 'items', label: ACADEMY_WORDS.exchangeItem },
  { key: 'closing', label: '월 마감' },
] as const;
type PointsTab = (typeof POINTS_TABS)[number]['key'];

// 포인트·쿠폰 (원장·실장): 흐름 안내, 학생 교환 쿠폰 사용 처리, 학생 포인트·교환, 포인트 규칙, 교환 상품, 학생 월 마감
export default function AcademyPointsPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="points" title="포인트·쿠폰" require="manager"
      header={{ description: '출석하면 포인트가 쌓이고, 포인트로 상품을 바꾸면 생긴 쿠폰을 학원에서 사용 처리해요.' }}>
      {(store) => <Points storeId={storeId} store={store} />}
    </AcademyShell>
  );
}

interface Counts {
  students: number | null;
  waiting: number | null;
  /** 켜진 교환 상품 */
  items: number | null;
  /** 켜진 포인트 규칙 */
  rules: number | null;
}

function Points({ storeId, store }: { storeId: number; store: MyStore }) {
  const me = useCurrentUser();
  const canManage = canManageStore(store.role, store.status);
  const [tab, setTab] = usePageTab(POINTS_TABS);
  // 탭에서 무언가 바꾸면 위 숫자도 다시 센다
  const [version, setVersion] = useState(0);
  const select = (key: PointsTab) => {
    setTab(key);
    setVersion((v) => v + 1);
  };

  const counts = useCounts(storeId, version);

  return (
    <>
      {counts && <PointsFlowGuide ruleCount={counts.rules} itemCount={counts.items} canManage={canManage} onOpen={select} />}
      <PointsSummary counts={counts} onOpen={select} />
      <PageTabs label="포인트·쿠폰" tabs={POINTS_TABS} current={tab} onSelect={select}>
        {tab === 'coupons' && (
          <IssuedPanel storeId={storeId} myUserId={me?.userId ?? null} refreshKey={version}
            recipient="STUDENT" title="학생 교환 쿠폰" />
        )}
        {tab === 'students' && <StudentPointsPanel storeId={storeId} />}
        {tab === 'rules' && <RewardRulesPanel storeId={storeId} canManage={canManage} />}
        {tab === 'items' && <ExchangeItemsPanel storeId={storeId} canManage={canManage} />}
        {tab === 'closing' && <StudentClosingPanel storeId={storeId} today={seoulToday()} />}
      </PageTabs>
    </>
  );
}

/**
 * 위쪽 숫자 (설계 ui-refresh 9장, 있는 API로): 학생 수 / 사용 대기 쿠폰(학생 교환 쿠폰 중 사용 가능) / 켜진 교환 상품,
 * 그리고 흐름 안내를 펼칠지 정하는 켜진 포인트 규칙 수. 하나가 실패해도 화면은 쓸 수 있게 그 숫자만 null
 */
function useCounts(storeId: number, version: number): Counts | null {
  const [counts, setCounts] = useState<Counts | null>(null);

  useEffect(() => {
    let ignore = false;
    const count = <T,>(request: Promise<T>, pick: (value: T) => number) => request.then(pick).catch(() => null);
    Promise.all([
      count(getStudentBalances(storeId), (list) => list.length),
      count(searchCoupons(storeId, { status: 'AVAILABLE', recipient: 'STUDENT', size: 1 }), (page) => page.totalElements),
      count(getExchangeItems(storeId), (list) => list.filter((i) => i.available).length),
      count(getRewardRules(storeId), (list) => list.filter((r) => r.active).length),
    ]).then(([students, waiting, items, rules]) => !ignore && setCounts({ students, waiting, items, rules }));
    return () => {
      ignore = true;
    };
  }, [storeId, version]);

  return counts;
}

/** 숫자 3칸. 누르면 그 탭으로 (공용 Stat과 같은 모양의 버튼. 숫자 옆 이름이 늘 함께 보인다) */
function PointsSummary({ counts, onOpen }: { counts: Counts | null; onOpen: (tab: PointsTab) => void }) {
  if (!counts) {
    return (
      <div aria-busy="true" className="grid grid-cols-2 gap-2 sm:grid-cols-4">
        <span className="sr-only">불러오는 중</span>
        {[0, 1, 2].map((i) => <Skeleton key={i} className="h-20 w-full" />)}
      </div>
    );
  }
  const cells: { label: string; value: number | null; unit: string; tab: PointsTab; accent?: boolean }[] = [
    { label: '학생', value: counts.students, unit: '명', tab: 'students' },
    { label: '사용 대기 쿠폰', value: counts.waiting, unit: '장', tab: 'coupons', accent: true },
    { label: '켜진 교환 상품', value: counts.items, unit: '개', tab: 'items' },
  ];
  const tabLabel = (key: PointsTab) => POINTS_TABS.find((t) => t.key === key)!.label;
  return (
    <ul aria-label="포인트·쿠폰 요약" className="grid grid-cols-2 gap-2 sm:grid-cols-4">
      {cells.map((c) => (
        <li key={c.label}>
          <button type="button" data-testid="stat" onClick={() => onOpen(c.tab)}
            aria-label={`${c.label} ${c.value ?? '모름'}${c.value === null ? '' : c.unit}, ${tabLabel(c.tab)} 탭 열기`}
            className="flex w-full flex-col gap-1 rounded-2xl bg-foreground/[0.03] px-4 py-3 text-left hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-violet-600">
            <span className="text-xs text-muted-foreground">{c.label}</span>
            <span className={`text-3xl font-bold tabular-nums ${c.accent ? 'text-accent-strong' : 'text-foreground'}`}>
              {c.value === null ? '—' : c.value.toLocaleString()}
              {c.value !== null && <span className="ml-0.5 text-sm font-medium text-muted-foreground">{c.unit}</span>}
            </span>
          </button>
        </li>
      ))}
    </ul>
  );
}
