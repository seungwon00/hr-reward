import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router';
import { CalendarDays } from 'lucide-react';
import { getMyRecords, type WorkItem } from '@/api/attendance';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getMySchedules, type Schedule } from '@/api/schedule';
import { RewardProgressCard } from '@/components/attendance/reward-progress-card';
import { MyYearView } from '@/components/attendance/my-year-view';
import { MyPayrollCard } from '@/components/payroll/my-payroll-card';
import { TodayCard } from '@/components/attendance/today-card';
import { WorkCalendar } from '@/components/attendance/work-calendar';
import { WorkRecordList } from '@/components/attendance/work-record-list';
import { MyShiftSwapActions, MySwapHistory, OpenSwapsBadge } from '@/components/schedule/swap-panels';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { EmptyCalendar } from '@/components/illustrations/empty-calendar';
import { AppShell } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { PageHeader } from '@/components/ui/page-header';
import { Section } from '@/components/ui/section';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import { LoadingBlock } from '@/components/ui/skeleton';
import {
  addDays, businessDate, dayLabel, hoursLabel, scheduleLabel, seoulToday, totalWorkMinutes, weekStartOf,
} from '@/lib/schedule';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useMyStore } from '@/lib/useMyStore';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 근무 홈 (승인된 소속이면 역할 무관): 오늘 출퇴근, 이번 주·다음 주 내 근무 일정, 내 근무 기록
export default function WorkPage() {
  const storeId = Number(useParams().storeId);
  const { store, error: storeError, retry } = useMyStore(storeId);

  if (storeError) return <ShellError title="내 근무" error={storeError} onRetry={retry} />;
  if (store === undefined) return <ShellLoading />;
  if (store === null || !canUseWork(store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  return (
    <AppShell title={store.name} nav={<StoreNav store={store} current="work" />}
      tabs={<StoreGroupTabs store={store} current="work" />} storeType={store.type}
      header={<PageHeader eyebrow={store.name} title="내 근무" description="오늘 출퇴근하고, 내 근무 일정과 기록을 봐요." />}>
      <WorkContent storeId={storeId} canEditSchedules={canManageStore(store.role, store.status)}
        showRewards={store.role !== 'OWNER'}
        lessonsYearLink={store.type === 'ACADEMY' && !canManageStore(store.role, store.status)
          ? `/stores/${storeId}/my-classes?view=year` : undefined} />
    </AppShell>
  );
}

// 순서: 대타 구해요 배지 → 오늘 근무 → 보상 진행 상황 → 이번 달 예상 급여 → 내 근무 일정 → 내 대타 내역 → 내 근무 기록.
// 출근·퇴근·대타 받기·올리기·취소하면 나머지를 다시 불러온다. 사장님은 보상 대상이 아니라 진행 상황 카드가 없고,
// 인건비는 급여 화면에서 보므로 예상 급여 카드도 없다
function WorkContent({ storeId, canEditSchedules, showRewards, lessonsYearLink }: {
  storeId: number;
  canEditSchedules: boolean;
  showRewards: boolean;
  /** 학원 강사: 연간 보기에 "내 수업 연간 보기" 링크 */
  lessonsYearLink?: string;
}) {
  const [version, setVersion] = useState(0);
  const changed = () => setVersion((v) => v + 1);
  return (
    <>
      <OpenSwapsBadge storeId={storeId} refreshKey={version} onChanged={changed} />
      <TodayCard storeId={storeId} onChanged={changed} />
      {showRewards && <RewardProgressCard storeId={storeId} refreshKey={version} />}
      {showRewards && <MyPayrollCard storeId={storeId} refreshKey={version} />}
      <MySchedulePanel storeId={storeId} canEditSchedules={canEditSchedules} refreshKey={version}
        onChanged={changed} lessonsYearLink={lessonsYearLink} />
      <MySwapHistory storeId={storeId} refreshKey={version} />
      <MyRecordsPanel key={version} storeId={storeId} />
    </>
  );
}

type ScheduleView = 'calendar' | 'list' | 'year';

const VIEWS: { key: ScheduleView; label: string }[] = [
  { key: 'calendar', label: '달력' },
  { key: 'list', label: '목록' },
  { key: 'year', label: '연간' },
];

// 내 근무 일정: 달력(기본) / 목록 / 연간(본인 근무만) 전환
function MySchedulePanel({ storeId, canEditSchedules, refreshKey, onChanged, lessonsYearLink }: {
  storeId: number;
  canEditSchedules: boolean;
  refreshKey: number;
  onChanged: () => void;
  lessonsYearLink?: string;
}) {
  const terms = useOrgTerms();
  const [view, setView] = useState<ScheduleView>('calendar');
  // 달력에서 그 달 근무가 없을 때: 목록 보기 빈 화면과 같은 안내 (직원·강사는 요청 안내, 관리자는 근무표 링크)
  const calendarEmpty = (
    <p className="flex flex-wrap items-center gap-x-2 text-sm text-muted-foreground">
      {canEditSchedules
        ? <>이 달 근무 일정이 없어요. <Link to={`/stores/${storeId}/schedules`} className="font-medium text-violet-600 hover:underline">근무표에서 추가</Link></>
        : `근무 일정은 ${terms.owner}이 정해요. 필요하면 ${terms.owner}께 요청하세요.`}
    </p>
  );
  const tabs = (
    <div role="tablist" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
      {VIEWS.map(({ key, label }) => (
        <button key={key} type="button" role="tab" aria-selected={view === key} onClick={() => setView(key)}
          className={`rounded-xl px-4 py-1.5 text-sm font-medium transition-colors ${
            view === key ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
          }`}>
          {label}
        </button>
      ))}
    </div>
  );
  return (
    <Section title="내 근무 일정" action={tabs}>
      {view === 'calendar' && <WorkCalendar storeId={storeId} refreshKey={refreshKey} onChanged={onChanged} emptyNotice={calendarEmpty} />}
      {view === 'list' && <MyScheduleList key={refreshKey} storeId={storeId} canEditSchedules={canEditSchedules} onChanged={onChanged} />}
      {view === 'year' && <MyYearView key={refreshKey} storeId={storeId} lessonsLink={lessonsYearLink} />}
    </Section>
  );
}

const RECORD_DAYS = 14;

// 최근 2주 내 근무 기록 (지각·조퇴·일정 외 배지, 실근무 시간)
function MyRecordsPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyRecords(storeId, addDays(today, -(RECORD_DAYS - 1)), today)
      .then((result) => !ignore && setItems(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setItems([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, today]);

  return (
    <Section title="내 근무 기록" action={<span className="text-sm text-muted-foreground">최근 {RECORD_DAYS}일</span>}>
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        {items === null && <LoadingBlock />}
        {items?.length === 0 && !error && (
          <EmptyState title="최근 근무 기록이 없어요" description="출근하고 퇴근하면 여기에 기록이 쌓여요." />
        )}
        {items && items.length > 0 && <WorkRecordList items={items} emptyText="" />}
      </div>
    </Section>
  );
}

// 목록 보기: 이번 주·다음 주 일정과 주별 실근무 합계, 근무마다 대타 구하기·취소
function MyScheduleList({ storeId, canEditSchedules, onChanged }: {
  storeId: number;
  canEditSchedules: boolean;
  /** 대타를 올리거나 취소하면 부른다 (이 목록도 다시 그려진다) */
  onChanged: () => void;
}) {
  const handleError = useApiErrorHandler();
  const terms = useOrgTerms();
  const today = seoulToday();
  const thisWeek = weekStartOf(today);
  const [schedules, setSchedules] = useState<Schedule[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  // 대타 버튼이 실패하면 그 자리에 안내하고 목록만 다시 불러온다 (이미 받혔거나 시작한 근무일 수 있다)
  const swapFailed = (view: ErrorView | null) => {
    setError(view);
    if (view) getMySchedules(storeId, thisWeek, addDays(thisWeek, 13)).then(setSchedules).catch(() => undefined);
  };

  useEffect(() => {
    let ignore = false;
    getMySchedules(storeId, thisWeek, addDays(thisWeek, 13))
      .then((result) => !ignore && setSchedules(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setSchedules([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, thisWeek]);

  const weeks = [
    { label: '이번 주', from: thisWeek },
    { label: '다음 주', from: addDays(thisWeek, 7) },
  ];

  return (
    <div className="flex flex-col gap-6">
        <FormError message={error?.message} details={error?.details} />
        {schedules === null && <LoadingBlock />}
        {schedules?.length === 0 && !error && (
          // 직원·강사는 일정을 정할 수 없어 버튼 대신 요청 안내 (버튼 숨김은 화면에서만, 최종 판단은 서버)
          <EmptyState illustration={EmptyCalendar} title="이번 주·다음 주 근무 일정이 없어요"
            description={canEditSchedules
              ? '근무표에서 일정을 등록하면 여기에 보여요.'
              : `근무 일정은 ${terms.owner}이 정해요. 필요하면 ${terms.owner}께 요청하세요.`}
            action={canEditSchedules
              ? <Link to={`/stores/${storeId}/schedules`} className={buttonStyles.primarySmall}>근무표에서 일정 등록하기</Link>
              : undefined} />
        )}
        {schedules && schedules.length > 0 && weeks.map((week) => {
          const items = schedules.filter((s) => {
            const date = businessDate(s.startAt);
            return date >= week.from && date <= addDays(week.from, 6);
          });
          return (
            <section key={week.from} className="flex flex-col gap-2">
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <h3 className="text-sm font-medium text-muted-foreground">
                  {week.label} · {dayLabel(week.from)} ~ {dayLabel(addDays(week.from, 6))}
                </h3>
                <span data-testid="week-total" className="text-sm tabular-nums">
                  {/* 휴게시간을 뺀 실근무 시간 */}
                  총 <span className="font-semibold">{hoursLabel(totalWorkMinutes(items))}</span>
                </span>
              </div>
              {items.length === 0 ? (
                <p className="text-sm text-muted-foreground">
                  근무 일정이 없어요.
                  {canEditSchedules && (
                    <Link to={`/stores/${storeId}/schedules`} className="ml-2 font-medium text-violet-600 hover:underline">
                      근무표에서 일정 등록하기
                    </Link>
                  )}
                </p>
              ) : (
                <ul className="divide-y divide-border">
                  {items.map((s) => {
                    const date = businessDate(s.startAt);
                    const swap = s.swap;
                    return (
                      <li key={s.scheduleId} data-testid="my-schedule" className="flex flex-wrap items-center gap-3 py-3">
                        <CalendarDays className="h-4 w-4 text-violet-500" />
                        <span className={`w-24 text-sm ${date === today ? 'font-semibold text-violet-600' : ''}`}>
                          {dayLabel(date)}{date === today && ' 오늘'}
                        </span>
                        <span className="tabular-nums">{scheduleLabel(s)}</span>
                        {swap?.status === 'TAKEN' && (
                          <span title={`원래 ${swap.originalMemberName}님 근무`}
                            className="rounded-full bg-violet-500/10 px-2 py-0.5 text-xs font-medium text-violet-700 dark:text-violet-300">
                            대타
                          </span>
                        )}
                        <span className="ml-auto">
                          <MyShiftSwapActions storeId={storeId} schedule={s} onChanged={onChanged} onError={swapFailed} />
                        </span>
                      </li>
                    );
                  })}
                </ul>
              )}
            </section>
          );
        })}
    </div>
  );
}
