import { useCallback, useEffect, useState } from 'react';
import { Navigate, useParams, useSearchParams } from 'react-router';
import { RefreshCw } from 'lucide-react';
import { getPendingCorrections, getStoreRecords, getStoreToday, type WorkItem } from '@/api/attendance';
import { getClosedPeriodsBetween, type ClosedPeriod } from '@/api/closing';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { ClosingPanel } from '@/components/attendance/closing-panel';
import { CorrectionSheet, type CorrectionTarget } from '@/components/attendance/correction-sheet';
import { PendingCorrectionsPanel } from '@/components/attendance/pending-corrections-panel';
import { RecordHistorySheet } from '@/components/attendance/record-history-sheet';
import { FlagBadges } from '@/components/attendance/work-badges';
import { WorkRecordList } from '@/components/attendance/work-record-list';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell, Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { PageHeader } from '@/components/ui/page-header';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import { LoadingBlock } from '@/components/ui/skeleton';
import { clockTime, groupByStatus, isPastStart, itemDate, seoulNow, TODAY_GROUPS } from '@/lib/attendance';
import { isClosedDate } from '@/lib/closing';
import { canAddToSchedule, canEditRecord } from '@/lib/correction';
import { useCurrentUser } from '@/lib/currentUser';
import { addDays, hoursLabel, seoulToday, shiftLabel, weekStartOf } from '@/lib/schedule';
import { canManageStore } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useMyStore } from '@/lib/useMyStore';
import { josa, type OrgTerms, termsFor } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

type Tab = 'today' | 'records' | 'pending' | 'closing';

const TABS: Tab[] = ['today', 'records', 'pending', 'closing'];

/** 주소의 ?tab= (메뉴 "오늘"·"출퇴근"이 탭을 골라 들어온다). 없거나 모르는 값이면 오늘 */
const tabFromParam = (value: string | null): Tab => (TABS.includes(value as Tab) ? value as Tab : 'today');

const tabsFor = (terms: OrgTerms): { key: Tab; label: string }[] => [
  { key: 'today', label: '오늘' },
  { key: 'records', label: `${terms.member}별 기록` },
  { key: 'pending', label: '승인 대기' },
  { key: 'closing', label: '근태 마감' },
];

/**
 * 수정 권한 판단에 쓰는 보는 사람 정보. 매니저는 사장님 기록을 고칠 수 없고(서버 403),
 * 본인 기록은 직원과 같은 규칙(승인 요청이 될 수 있음)이라 own으로 구분한다
 */
export interface Viewer {
  isOwner: boolean;
  myMemberId: number | null;
  ownerMemberId: number | null;
}

const canManageRecordOf = (viewer: Viewer, memberId: number) => viewer.isOwner || memberId !== viewer.ownerMemberId;

// 출퇴근 현황 (MANAGER 이상)
export default function AttendancePage() {
  const storeId = Number(useParams().storeId);
  const { store, error, retry } = useMyStore(storeId);
  // 탭은 주소(?tab=)에 둔다: 메뉴에서 탭을 골라 들어오고, 새로고침해도 유지된다
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = tabFromParam(searchParams.get('tab'));
  const setTab = (next: Tab) => setSearchParams({ tab: next }, { replace: true });
  const handleError = useApiErrorHandler();
  const me = useCurrentUser();
  const [members, setMembers] = useState<StoreMember[]>([]);
  const [pendingCount, setPendingCount] = useState(0);
  const [pendingKey, setPendingKey] = useState(0);
  const manager = store ? canManageStore(store.role, store.status) : false;
  const terms = termsFor(store?.type);

  useEffect(() => {
    if (!manager) return;
    let ignore = false;
    getMembers(storeId, 'ACTIVE')
      .then((result) => !ignore && setMembers(result))
      .catch((e: unknown) => !ignore && handleError(e));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, manager]);

  // 탭의 "승인 대기 N" 배지. 수정·승인·거절할 때마다 다시 센다
  useEffect(() => {
    if (!manager) return;
    let ignore = false;
    getPendingCorrections(storeId)
      .then((result) => !ignore && setPendingCount(result.count))
      .catch(() => undefined);
    return () => {
      ignore = true;
    };
  }, [storeId, manager, pendingKey]);
  const refreshPending = useCallback(() => setPendingKey((k) => k + 1), []);

  if (error) return <ShellError title="출퇴근" error={error} onRetry={retry} wide />;
  if (store === undefined) return <ShellLoading wide />;
  if (store === null || !canManageStore(store.role, store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  const tabs = (
    <div role="tablist" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
      {tabsFor(terms).map(({ key, label }) => (
        <button key={key} type="button" role="tab" aria-selected={tab === key} onClick={() => setTab(key)}
          className={`rounded-xl px-4 py-1.5 text-sm font-medium transition-colors ${
            tab === key ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
          }`}>
          {label}
          {key === 'pending' && pendingCount > 0 && (
            <span data-testid="pending-count" className="ml-1.5 rounded-full bg-amber-500 px-1.5 py-0.5 text-xs font-semibold tabular-nums text-white">
              {pendingCount}
            </span>
          )}
        </button>
      ))}
    </div>
  );

  // 매장은 오늘 탭이 메뉴 "오늘", 다른 탭이 "출퇴근". 학원은 모두 "강사" 묶음의 출퇴근
  const section = store.type !== 'ACADEMY' && tab === 'today' ? 'today' : 'attendance';

  const viewer: Viewer = {
    isOwner: store.role === 'OWNER',
    myMemberId: members.find((m) => m.userId === me?.userId)?.memberId ?? null,
    ownerMemberId: members.find((m) => m.role === 'OWNER')?.memberId ?? null,
  };

  return (
    <AppShell title={store.name} nav={<StoreNav store={store} current={section} />}
      tabs={<StoreGroupTabs store={store} current={section} />} wide storeType={store.type}
      header={section === 'today'
        ? <PageHeader eyebrow={store.name} title="오늘" description={`오늘 ${terms.member} 출근 현황이에요.`} />
        : <PageHeader eyebrow={store.name} title="출퇴근" description="출퇴근 기록과 수정 요청, 근태 마감을 처리해요." />}>
      {tab === 'today' && <TodayPanel storeId={storeId} tabs={tabs} />}
      {tab === 'records' && (
        <RecordsPanel storeId={storeId} tabs={tabs} members={members} viewer={viewer} onChanged={refreshPending} />
      )}
      {tab === 'pending' && (
        <PendingCorrectionsPanel storeId={storeId} isOwner={viewer.isOwner} myMemberId={viewer.myMemberId} tabs={tabs}
          onChanged={refreshPending} />
      )}
      {tab === 'closing' && (
        <ClosingPanel storeId={storeId} isOwner={viewer.isOwner} tabs={tabs}
          canRevert={(memberId) => canManageRecordOf(viewer, memberId)} onShowPending={() => setTab('pending')} />
      )}
    </AppShell>
  );
}

function TodayPanel({ storeId, tabs }: { storeId: number; tabs: React.ReactNode }) {
  const handleError = useApiErrorHandler();
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [loadedAt, setLoadedAt] = useState(() => seoulNow());

  const load = useCallback(async () => {
    setError(null);
    try {
      setItems(await getStoreToday(storeId));
      setLoadedAt(seoulNow());
    } catch (e) {
      setError(handleError(e));
      setItems((prev) => prev ?? []);
    }
  }, [handleError, storeId]);

  useEffect(() => {
    let ignore = false;
    getStoreToday(storeId)
      .then((result) => !ignore && setItems(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setItems([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const groups = items ? groupByStatus(items) : null;
  const action = (
    <div className="flex flex-wrap items-center gap-2">
      {tabs}
      <button type="button" aria-label="새로고침" className={buttonStyles.secondary} onClick={() => void load()}>
        <RefreshCw className="h-4 w-4" />
      </button>
    </div>
  );

  return (
    <Panel title="오늘 출근 현황" action={action}>
      <div className="flex flex-col gap-6">
        <FormError message={error?.message} details={error?.details} />
        {groups === null && <LoadingBlock />}
        {items?.length === 0 && <p className="text-sm text-muted-foreground">오늘 근무 일정과 출근 기록이 없어요.</p>}
        {groups && items && items.length > 0 && (
          <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            {TODAY_GROUPS.filter((g) => groups[g.key].length > 0 || g.key !== 'MISSING_CLOCK_OUT').map((g) => (
              <section key={g.key} data-testid={`today-group-${g.key}`} className="flex flex-col gap-2 rounded-2xl border border-border p-4">
                <h3 className="flex items-center justify-between text-sm font-semibold">
                  {g.label}
                  <span className="tabular-nums text-violet-600">{groups[g.key].length}</span>
                </h3>
                {groups[g.key].length === 0 ? (
                  <p className="text-xs text-muted-foreground">없음</p>
                ) : (
                  <ul className="flex flex-col divide-y divide-border">
                    {groups[g.key].map((i) => (
                      <li key={`${i.scheduleId ?? 'u'}-${i.attendanceId ?? 'n'}`} className="flex flex-col gap-1 py-2 text-sm">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span className="font-medium">{i.memberName}</span>
                          <FlagBadges item={i} />
                          {isPastStart(i, loadedAt) && (
                            <span className="rounded-full bg-destructive/10 px-2 py-0.5 text-xs font-medium text-destructive">
                              시작 시각 지남
                            </span>
                          )}
                        </div>
                        <span className="tabular-nums text-xs text-muted-foreground">
                          {i.scheduledStartAt && i.scheduledEndAt ? `일정 ${shiftLabel(i.scheduledStartAt, i.scheduledEndAt)}` : '일정 외 근무'}
                          {i.clockInAt && ` · 출근 ${clockTime(i.clockInAt)}`}
                          {i.clockOutAt && ` · 퇴근 ${clockTime(i.clockOutAt)}`}
                          {i.workMinutes !== null && ` · 실근무 ${hoursLabel(i.workMinutes)}`}
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            ))}
          </div>
        )}
      </div>
    </Panel>
  );
}

/**
 * 직원별 근무 기록. 기록을 바로 고치거나(다른 직원 기록은 매장 설정과 관계없이 바로 반영),
 * 결근 일정·지난 날에 기록을 추가하고, 수정된 기록의 이력을 보고 되돌린다. 마감된 날은 고칠 수 없다
 */
function RecordsPanel({ storeId, tabs, members, viewer, onChanged }: {
  storeId: number;
  tabs: React.ReactNode;
  members: StoreMember[];
  viewer: Viewer;
  onChanged: () => void;
}) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [memberId, setMemberId] = useState<number | ''>('');
  const [from, setFrom] = useState(() => weekStartOf(today));
  const [to, setTo] = useState(today);
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [loading, setLoading] = useState(false);
  const [closed, setClosed] = useState<ClosedPeriod[]>([]);
  const [target, setTarget] = useState<CorrectionTarget | null>(null);
  const [historyId, setHistoryId] = useState<number | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  // 이력 시트를 연 기록 (되돌리기 버튼을 보일지)
  const [historyItem, setHistoryItem] = useState<WorkItem | null>(null);

  const search = async (keepNotice = false) => {
    setError(null);
    if (!keepNotice) setNotice(null);
    setLoading(true);
    try {
      const [records, periods] = await Promise.all([
        getStoreRecords(storeId, from, to, memberId === '' ? undefined : memberId),
        getClosedPeriodsBetween(storeId, from, to),
      ]);
      setItems(records);
      setClosed(periods);
    } catch (e) {
      setError(handleError(e));
    } finally {
      setLoading(false);
    }
  };

  const changed = (message: string) => {
    setTarget(null);
    setHistoryId(null);
    setHistoryItem(null);
    setNotice(message);
    onChanged();
    void search(true);
  };

  const selectedMember = members.find((m) => m.memberId === memberId);
  // 지난 날의 일정 외 근무 추가 (직원을 골랐을 때). 기본 날짜는 조회 끝 날, 오늘 이후면 어제
  const addDate = to < today ? to : addDays(today, -1);

  const rowActions = (i: WorkItem) => {
    const locked = isClosedDate(itemDate(i), closed);
    const manageable = canManageRecordOf(viewer, i.memberId);
    return (
      <span className="inline-flex gap-1.5">
        {!locked && manageable && canEditRecord(i) && (
          <button type="button" className="text-sm font-medium text-violet-600 hover:underline"
            onClick={() => setTarget({ kind: 'edit', item: i })}>
            수정
          </button>
        )}
        {!locked && manageable && canAddToSchedule(i) && (
          <button type="button" className="text-sm font-medium text-violet-600 hover:underline"
            onClick={() => setTarget({ kind: 'add', date: itemDate(i), item: i, memberId: i.memberId, memberName: i.memberName })}>
            기록 추가
          </button>
        )}
        {i.corrected && i.attendanceId !== null && (
          <button type="button" className="text-sm font-medium text-muted-foreground hover:underline"
            onClick={() => { setHistoryItem(i); setHistoryId(i.attendanceId); }}>
            이력
          </button>
        )}
      </span>
    );
  };

  const completed = items?.filter((i) => i.workMinutes !== null) ?? [];
  const summary = items && {
    work: completed.reduce((sum, i) => sum + (i.workMinutes ?? 0), 0),
    late: items.filter((i) => i.late).length,
    earlyLeave: items.filter((i) => i.earlyLeave).length,
    absent: items.filter((i) => i.status === 'ABSENT').length,
    missing: items.filter((i) => i.status === 'MISSING_CLOCK_OUT').length,
  };

  return (
    <Panel title={`${terms.member}별 근무 기록`} action={tabs}>
      <div className="flex flex-col gap-5">
        <form className="flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); void search(); }}>
          <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            {terms.member}
            <select value={memberId} onChange={(e) => setMemberId(e.target.value === '' ? '' : Number(e.target.value))}
              className="rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm text-foreground focus:border-violet-400/70 focus:outline-none">
              <option value="">전체</option>
              {members.map((m) => <option key={m.memberId} value={m.memberId}>{m.name}</option>)}
            </select>
          </label>
          <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            시작일
            <input type="date" required value={from} max={to} onChange={(e) => setFrom(e.target.value)}
              className="rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm text-foreground focus:border-violet-400/70 focus:outline-none" />
          </label>
          <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            종료일
            <input type="date" required value={to} min={from} onChange={(e) => setTo(e.target.value)}
              className="rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm text-foreground focus:border-violet-400/70 focus:outline-none" />
          </label>
          <button type="submit" disabled={loading} className={buttonStyles.primarySmall}>{loading ? '조회 중...' : '조회'}</button>
          <span className="pb-2.5 text-xs text-muted-foreground">최대 42일</span>
          {selectedMember && canManageRecordOf(viewer, selectedMember.memberId) && (
            <button type="button" className={`${buttonStyles.secondary} ml-auto`}
              onClick={() => setTarget({ kind: 'add', date: addDate, memberId: selectedMember.memberId, memberName: selectedMember.name })}>
              {selectedMember.name}님 기록 추가
            </button>
          )}
        </form>

        <FormError message={error?.message} details={error?.details} />
        {notice && <p role="status" data-testid="correction-notice" className="text-sm text-violet-600">{notice}</p>}

        {summary && (
          <p data-testid="records-summary" className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
            <span>실근무 합계 <span className="font-semibold tabular-nums">{hoursLabel(summary.work)}</span></span>
            <span>지각 <span className="font-semibold tabular-nums">{summary.late}</span></span>
            <span>조퇴 <span className="font-semibold tabular-nums">{summary.earlyLeave}</span></span>
            <span>결근 <span className="font-semibold tabular-nums">{summary.absent}</span></span>
            <span>미퇴근 <span className="font-semibold tabular-nums">{summary.missing}</span></span>
          </p>
        )}
        {items === null
          ? <p className="text-sm text-muted-foreground">{josa(terms.member, '과')} 기간을 고른 뒤 조회하세요.</p>
          : <WorkRecordList items={items} showMember={memberId === ''} emptyText="해당 기간의 근무 기록이 없어요." actions={rowActions} />}
        <p className="text-xs text-muted-foreground">
          조회 기간: {from} ~ {to}{addDays(from, 41) < to && ' (42일을 넘으면 조회할 수 없어요)'}
        </p>
      </div>

      <CorrectionSheet storeId={storeId} target={target}
        own={target !== null && (target.kind === 'edit' ? target.item.memberId : target.memberId) === viewer.myMemberId}
        onClose={() => setTarget(null)} onSaved={changed} />
      <RecordHistorySheet storeId={storeId} attendanceId={historyId}
        canRevert={historyItem !== null && canManageRecordOf(viewer, historyItem.memberId)
          && !isClosedDate(itemDate(historyItem), closed)}
        onClose={() => { setHistoryId(null); setHistoryItem(null); }} onReverted={changed} />
    </Panel>
  );
}
