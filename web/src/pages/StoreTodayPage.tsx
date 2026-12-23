import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { RefreshCw } from 'lucide-react';
import { getPendingCorrections, getStoreToday, type WorkItem } from '@/api/attendance';
import type { ErrorView } from '@/api/errorMessage';
import type { MyStore } from '@/api/store';
import { TodayCard } from '@/components/attendance/today-card';
import { FlagBadges, StatusBadge } from '@/components/attendance/work-badges';
import { EmptyCalendar } from '@/components/illustrations/empty-calendar';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { AppShell } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { PageHeader } from '@/components/ui/page-header';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { clockTime, isPastStart, seoulNow, todayItems, todaySummary } from '@/lib/attendance';
import { shiftLabel } from '@/lib/schedule';
import { termsFor } from '@/lib/orgTerms';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

/**
 * 매장 사장님·매니저의 첫 화면 "오늘" (설계 ui-refresh 2.2, PR 3d).
 * 기존 API(출퇴근 현황·수정 대기·내 근무)만 조합한다: 출근·지각·미출근·승인 대기 숫자, 오늘 근무자, (매니저) 내 출퇴근.
 * 숫자는 출퇴근 화면 오늘 탭과 같은 함수(todaySummary → groupByStatus)로 센다
 */
export default function StoreTodayPage({ store }: { store: MyStore }) {
  const storeId = store.storeId;
  const terms = termsFor(store.type);
  const handleError = useApiErrorHandler();
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [pending, setPending] = useState<number | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [loadedAt, setLoadedAt] = useState(() => seoulNow());
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion((v) => v + 1), []);

  useEffect(() => {
    let ignore = false;
    getStoreToday(storeId)
      .then((result) => {
        if (ignore) return;
        setError(null);
        setItems(result);
        setLoadedAt(seoulNow());
      })
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setItems((prev) => prev ?? []);
      });
    // 승인 대기 숫자는 못 불러와도 나머지 화면은 보여 준다 ("–")
    getPendingCorrections(storeId)
      .then((result) => !ignore && setPending(result.count))
      .catch(() => !ignore && setPending(null));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, version]);

  const today = items ? todayItems(items, loadedAt) : null;
  const summary = items ? todaySummary(items, loadedAt) : null;

  return (
    <AppShell title={store.name} nav={<StoreNav store={store} current="today" />}
      tabs={<StoreGroupTabs store={store} current="today" />} storeType={store.type} wide
      header={<PageHeader eyebrow={store.name} title="오늘" description={`오늘 ${terms.member} 출근 현황과 처리할 일을 봐요.`} />}>
      {/* 매니저는 매장에서 함께 일하므로 내 출퇴근 버튼을 맨 위에 (사장님은 내 근무 화면에서) */}
      {store.role === 'MANAGER' && <TodayCard storeId={storeId} onChanged={reload} title="내 출퇴근" />}

      <FormError message={error?.message} details={error?.details} />

      {summary === null ? <LoadingBlock lines={2} /> : (
        <div className="flex flex-col gap-2">
          <StatRow label="오늘 요약">
            <Stat label="출근" value={summary.clockedIn} unit="명" />
            <Stat label="지각" value={summary.late} unit="명" />
            <Stat label="미출근" value={summary.noShow} unit="명" />
            <Stat label="승인 대기" value={pending ?? '–'} unit={pending === null ? undefined : '건'} tone={pending ? 'accent' : 'default'} />
          </StatRow>
          {pending !== null && pending > 0 && (
            <Link to={`/stores/${storeId}/attendance?tab=pending`} data-testid="pending-link"
              className="self-end text-sm font-medium text-violet-600 hover:underline">
              승인 대기 {pending}건 처리하기
            </Link>
          )}
        </div>
      )}

      <Section title={`오늘 근무 ${terms.member}`}
        action={(
          <div className="flex items-center gap-2">
            <Link to={`/stores/${storeId}/attendance`} className={buttonStyles.secondary}>출퇴근 자세히</Link>
            <button type="button" aria-label="새로고침" className={buttonStyles.secondary} onClick={reload}>
              <RefreshCw className="h-4 w-4" />
            </button>
          </div>
        )}>
        {today === null && <LoadingBlock />}
        {today?.length === 0 && (
          <EmptyState illustration={EmptyCalendar} title="오늘 근무가 없어요"
            description="근무표에 오늘 근무를 넣으면 여기서 출근 현황을 볼 수 있어요."
            action={<Link to={`/stores/${storeId}/schedules`} className={buttonStyles.primarySmall}>근무표 짜기</Link>} />
        )}
        {today && today.length > 0 && (
          <ul className="flex flex-col divide-y divide-border" data-testid="today-workers">
            {today.map((i) => (
              <li key={`${i.scheduleId ?? 'u'}-${i.attendanceId ?? 'n'}`} data-testid="today-worker"
                className="flex flex-col gap-1 py-3 text-sm sm:flex-row sm:items-center sm:justify-between">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span className="font-medium">{i.memberName}</span>
                  <WorkerBadge item={i} now={loadedAt} />
                  <FlagBadges item={i} />
                </div>
                <span className="tabular-nums text-xs text-muted-foreground">
                  {i.scheduledStartAt && i.scheduledEndAt ? shiftLabel(i.scheduledStartAt, i.scheduledEndAt) : '일정 외 근무'}
                  {i.clockInAt && ` · 출근 ${clockTime(i.clockInAt)}`}
                  {i.clockOutAt && ` · 퇴근 ${clockTime(i.clockOutAt)}`}
                </span>
              </li>
            ))}
          </ul>
        )}
      </Section>
    </AppShell>
  );
}

/** 출근 전이면 시작 시각 기준 미출근(지남)/예정(전), 나머지는 근무 상태 (결근은 배지로만) */
function WorkerBadge({ item, now }: { item: WorkItem; now: string }) {
  if (item.status !== 'BEFORE_WORK') return <StatusBadge status={item.status} />;
  return isPastStart(item, now)
    ? <span className="whitespace-nowrap rounded-full bg-destructive/10 px-2 py-0.5 text-xs font-medium text-destructive">미출근</span>
    : <span className="whitespace-nowrap rounded-full bg-foreground/5 px-2 py-0.5 text-xs font-medium text-muted-foreground">예정</span>;
}
