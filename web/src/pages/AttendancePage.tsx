import { useCallback, useEffect, useState } from 'react';
import { Navigate, useParams } from 'react-router';
import { RefreshCw } from 'lucide-react';
import { getStoreRecords, getStoreToday, type WorkItem } from '@/api/attendance';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getMembers, type StoreMember } from '@/api/store';
import { ClosingPanel } from '@/components/attendance/closing-panel';
import { FlagBadges } from '@/components/attendance/work-badges';
import { WorkRecordList } from '@/components/attendance/work-record-list';
import { StoreNav } from '@/components/store/store-nav';
import { AppShell, Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { clockTime, groupByStatus, isPastStart, seoulNow, TODAY_GROUPS } from '@/lib/attendance';
import { addDays, hoursLabel, seoulToday, shiftLabel, weekStartOf } from '@/lib/schedule';
import { canManageStore } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useMyStore } from '@/lib/useMyStore';

type Tab = 'today' | 'records' | 'closing';

const TABS: { key: Tab; label: string }[] = [
  { key: 'today', label: '오늘' },
  { key: 'records', label: '직원별 기록' },
  { key: 'closing', label: '근태 마감' },
];

// 출퇴근 현황 (MANAGER 이상)
export default function AttendancePage() {
  const storeId = Number(useParams().storeId);
  const { store, error } = useMyStore(storeId);
  const [tab, setTab] = useState<Tab>('today');

  if (error) {
    return <AppShell title="출퇴근 현황"><FormError message={error.message} details={error.details} /></AppShell>;
  }
  if (store === undefined) {
    return <AppShell title="출퇴근 현황"><p className="text-muted-foreground">불러오는 중...</p></AppShell>;
  }
  if (store === null || !canManageStore(store.role, store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  const tabs = (
    <div role="tablist" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
      {TABS.map(({ key, label }) => (
        <button key={key} type="button" role="tab" aria-selected={tab === key} onClick={() => setTab(key)}
          className={`rounded-xl px-4 py-1.5 text-sm font-medium transition-colors ${
            tab === key ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
          }`}>
          {label}
        </button>
      ))}
    </div>
  );

  return (
    <AppShell title={store.name} description={<StoreNav store={store} current="attendance" />} wide>
      {tab === 'today' && <TodayPanel storeId={storeId} tabs={tabs} />}
      {tab === 'records' && <RecordsPanel storeId={storeId} tabs={tabs} />}
      {tab === 'closing' && <ClosingPanel storeId={storeId} isOwner={store.role === 'OWNER'} tabs={tabs} />}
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
        {groups === null && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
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

function RecordsPanel({ storeId, tabs }: { storeId: number; tabs: React.ReactNode }) {
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [members, setMembers] = useState<StoreMember[]>([]);
  const [memberId, setMemberId] = useState<number | ''>('');
  const [from, setFrom] = useState(() => weekStartOf(today));
  const [to, setTo] = useState(today);
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    let ignore = false;
    getMembers(storeId, 'ACTIVE')
      .then((result) => !ignore && setMembers(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const search = async () => {
    setError(null);
    setLoading(true);
    try {
      setItems(await getStoreRecords(storeId, from, to, memberId === '' ? undefined : memberId));
    } catch (e) {
      setError(handleError(e));
    } finally {
      setLoading(false);
    }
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
    <Panel title="직원별 근무 기록" action={tabs}>
      <div className="flex flex-col gap-5">
        <form className="flex flex-wrap items-end gap-3" onSubmit={(e) => { e.preventDefault(); void search(); }}>
          <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
            직원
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
        </form>

        <FormError message={error?.message} details={error?.details} />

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
          ? <p className="text-sm text-muted-foreground">직원과 기간을 고른 뒤 조회하세요.</p>
          : <WorkRecordList items={items} showMember={memberId === ''} emptyText="해당 기간의 근무 기록이 없어요." />}
        <p className="text-xs text-muted-foreground">
          조회 기간: {from} ~ {to}{addDays(from, 41) < to && ' (42일을 넘으면 조회할 수 없어요)'}
        </p>
      </div>
    </Panel>
  );
}
