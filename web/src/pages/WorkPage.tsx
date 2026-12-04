import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router';
import { CalendarDays } from 'lucide-react';
import { getMyRecords, type WorkItem } from '@/api/attendance';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import { getMySchedules, type Schedule } from '@/api/schedule';
import { RewardProgressCard } from '@/components/attendance/reward-progress-card';
import { TodayCard } from '@/components/attendance/today-card';
import { WorkCalendar } from '@/components/attendance/work-calendar';
import { WorkRecordList } from '@/components/attendance/work-record-list';
import { StoreNav } from '@/components/store/store-nav';
import { AppShell, Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import {
  addDays, businessDate, dayLabel, hoursLabel, scheduleLabel, seoulToday, totalWorkMinutes, weekStartOf,
} from '@/lib/schedule';
import { canManageStore, canUseWork } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useMyStore } from '@/lib/useMyStore';

// 근무 홈 (승인된 소속이면 역할 무관): 오늘 출퇴근, 이번 주·다음 주 내 근무 일정, 내 근무 기록
export default function WorkPage() {
  const storeId = Number(useParams().storeId);
  const { store, error: storeError } = useMyStore(storeId);

  if (storeError) {
    return <AppShell title="근무"><FormError message={storeError.message} details={storeError.details} /></AppShell>;
  }
  if (store === undefined) {
    return <AppShell title="근무"><p className="text-muted-foreground">불러오는 중...</p></AppShell>;
  }
  if (store === null || !canUseWork(store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  return (
    <AppShell title={store.name} description={<StoreNav store={store} current="work" />}>
      <WorkContent storeId={storeId} canEditSchedules={canManageStore(store.role, store.status)}
        showRewards={store.role !== 'OWNER'} />
    </AppShell>
  );
}

// 순서: 오늘 근무 → 보상 진행 상황 → 내 근무 일정 → 내 근무 기록. 출근·퇴근하면 진행 상황·달력·기록을 다시 불러온다.
// 사장님은 보상 대상이 아니라 진행 상황 카드가 없다
function WorkContent({ storeId, canEditSchedules, showRewards }: {
  storeId: number;
  canEditSchedules: boolean;
  showRewards: boolean;
}) {
  const [version, setVersion] = useState(0);
  return (
    <>
      <TodayCard storeId={storeId} onChanged={() => setVersion((v) => v + 1)} />
      {showRewards && <RewardProgressCard storeId={storeId} refreshKey={version} />}
      <MySchedulePanel storeId={storeId} canEditSchedules={canEditSchedules} refreshKey={version}
        onChanged={() => setVersion((v) => v + 1)} />
      <MyRecordsPanel key={version} storeId={storeId} />
    </>
  );
}

type ScheduleView = 'calendar' | 'list';

const VIEWS: { key: ScheduleView; label: string }[] = [
  { key: 'calendar', label: '달력' },
  { key: 'list', label: '목록' },
];

// 내 근무 일정: 달력(기본) / 목록 전환
function MySchedulePanel({ storeId, canEditSchedules, refreshKey, onChanged }: {
  storeId: number;
  canEditSchedules: boolean;
  refreshKey: number;
  onChanged: () => void;
}) {
  const [view, setView] = useState<ScheduleView>('calendar');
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
    <Panel title="내 근무 일정" action={tabs}>
      {view === 'calendar'
        ? <WorkCalendar storeId={storeId} refreshKey={refreshKey} onChanged={onChanged} />
        : <MyScheduleList key={refreshKey} storeId={storeId} canEditSchedules={canEditSchedules} />}
    </Panel>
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
    <Panel title="내 근무 기록" action={<span className="text-sm text-muted-foreground">최근 {RECORD_DAYS}일</span>}>
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        {items === null
          ? <p className="text-sm text-muted-foreground">불러오는 중...</p>
          : <WorkRecordList items={items} emptyText="최근 근무 기록이 없어요." />}
      </div>
    </Panel>
  );
}

// 목록 보기: 이번 주·다음 주 일정과 주별 실근무 합계
function MyScheduleList({ storeId, canEditSchedules }: { storeId: number; canEditSchedules: boolean }) {
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const thisWeek = weekStartOf(today);
  const [schedules, setSchedules] = useState<Schedule[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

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
        {schedules === null && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {schedules && weeks.map((week) => {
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
                    return (
                      <li key={s.scheduleId} data-testid="my-schedule" className="flex items-center gap-3 py-3">
                        <CalendarDays className="h-4 w-4 text-violet-500" />
                        <span className={`w-24 text-sm ${date === today ? 'font-semibold text-violet-600' : ''}`}>
                          {dayLabel(date)}{date === today && ' 오늘'}
                        </span>
                        <span className="tabular-nums">{scheduleLabel(s)}</span>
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
