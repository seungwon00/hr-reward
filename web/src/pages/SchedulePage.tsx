import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, Navigate, useParams, useSearchParams } from 'react-router';
import { ChevronDown, Copy, Lock, Plus } from 'lucide-react';
import { Popover } from 'radix-ui';
import { ApiError } from '@/api/client';
import { getClosedPeriodsBetween, type ClosedPeriod } from '@/api/closing';
import { FORBIDDEN_MESSAGE, toErrorView, type ErrorView } from '@/api/errorMessage';
import {
  copyPreviousWeek, createSchedule, deleteSchedule, getSchedules, updateSchedule, type Schedule,
} from '@/api/schedule';
import { getMembers } from '@/api/store';
import { cancelSwap, openSwap, revertSwap } from '@/api/swap';
import { CalendarHeader, type CalendarView } from '@/components/calendar/calendar-header';
import { WeekTimeGrid, type TimeGridColumn } from '@/components/calendar/week-time-grid';
import { ScheduleYearView } from '@/components/schedule/schedule-year-view';
import { ShiftDescription } from '@/components/schedule/swap-panels';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { AppShell } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { PageHeader } from '@/components/ui/page-header';
import { ShellError, ShellLoading } from '@/components/ui/page-state';
import { LoadingBlock, Skeleton } from '@/components/ui/skeleton';
import { NumberFieldError, NumberInput } from '@/components/ui/number-input';
import {
  addDays, breakLabel, businessDate, dayLabel, hoursLabel, monthDayLabel, isBreakBelowLegalMinimum, isWeeklyHolidayAllowanceEligible,
  legalMinimumBreakMinutes, requiredBreakForWork, scheduleLabel, seoulToday, shiftLabel, shiftMinutes, shiftTimes, toShiftRange, weekDates, weekStartOf,
} from '@/lib/schedule';
import { monthLabel } from '@/lib/calendar';
import { DAY_MINUTES, hourRange, initialScrollMinute, minutesOf, type TimeBlock } from '@/lib/calendarLayout';
import { isClosedDate } from '@/lib/closing';
import { useNumberField } from '@/lib/numberField';
import {
  boardRange, clampWeeks, expandedWeekStarts, maxExpandWeeks, monthOfWeek, monthWorkMinutes,
  readExpandedWeeks, weekWorkMinutes, writeExpandedWeeks,
} from '@/lib/scheduleExpand';
import { termsFor } from '@/lib/orgTerms';
import { canManageStore } from '@/lib/storeRole';
import { seoulNow } from '@/lib/attendance';
import { canOpenSwap, canRevertSwap, SCHEDULE_CHANGED_CODE, swapChipLabel, swapShiftLabel } from '@/lib/swap';
import { useConfirm } from '@/lib/useConfirm';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { MD_QUERY, useMediaQuery } from '@/lib/useMediaQuery';
import { useMyStore } from '@/lib/useMyStore';
import { josa } from '@/lib/orgTerms';
import { useOrgTerms } from '@/lib/useOrgTerms';

// 근무표 (MANAGER 이상): 주간 보기를 아래로 끌어 그 달 마지막 주까지 여러 주 펼친다
export default function SchedulePage() {
  const storeId = Number(useParams().storeId);
  const { store, error, retry } = useMyStore(storeId);
  const [params] = useSearchParams();

  if (error) return <ShellError title="근무표" error={error} onRetry={retry} wide />;
  if (store === undefined) return <ShellLoading wide />;
  if (store === null || !canManageStore(store.role, store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  return (
    <AppShell title={store.name} nav={<StoreNav store={store} current="schedules" />}
      tabs={<StoreGroupTabs store={store} current="schedules" />} storeType={store.type} wide
      header={<PageHeader eyebrow={store.name} title="근무표"
        description={`${termsFor(store.type).member} 근무를 짜고, 주휴 대상을 확인해요.`} />}>
      {params.get('view') === 'year' ? <YearBoard storeId={storeId} /> : <WeeklyBoard storeId={storeId} />}
    </AppShell>
  );
}

interface Row {
  memberId: number;
  name: string;
  /** 근무 중(ACTIVE) 직원만 새 일정을 등록할 수 있다. 퇴사한 직원은 지난 일정만 남아 있다 */
  active: boolean;
}

// new: 상단 "근무 추가" 버튼. 직원과 날짜를 폼에서 고른다
type Editing =
  /**
   * 상단 "근무 추가"(직원·날짜를 고름). date가 있으면 그 날짜로 시작 (모바일 요일 카드, 시간대 보기의 빈 칸).
   * slot은 같은 날짜의 여러 빈 칸(시간대 보기)을 서로 다른 창으로 구분하는 데만 쓴다
   */
  | { mode: 'new'; date?: string; slot?: string }
  | { mode: 'create'; row: Row; date: string }
  | { mode: 'edit'; row: Row; schedule: Schedule };

interface Board {
  rows: Row[];
  /** 그 달 전체(boardRange) 일정. 펼칠 수 있는 모든 주와 이번 달 합계를 한 번에 그린다 */
  schedules: Schedule[];
  /** 조회 기간과 겹치는 근태 마감. 마감된 날은 일정을 바꿀 수 없다 */
  closed: ClosedPeriod[];
}

/**
 * 칸 크기 (보기 크기 버튼 대신 고정). 모바일(sm 미만)은 기존 크기.
 * cell: 칸 안의 모든 요소(칩, 추가 버튼, 빈 칸) 높이. 같게 맞춰야 근무 1건인 행과 빈 행의 높이가 같다.
 * time: 칩 시간 글자. 칩 자체를 컨테이너로 삼아 좁을수록 줄인다(@max-*는 반응형 sm:보다 뒤에 생성되어 우선한다)
 */
const SIZE = {
  cell: 'h-8 sm:h-10',
  time: 'text-xs sm:text-sm @max-[6.5rem]:text-xs @max-[5.5rem]:text-[0.65rem] @max-[4.5rem]:text-[0.55rem]',
  sub: 'text-[0.6rem] sm:text-[0.7rem]',
};

// 가로 스크롤이 생겨도 직원 이름(왼쪽)과 주간 합계(오른쪽) 열은 고정
const STICKY_LEFT = 'sticky left-0 z-10 border-r border-border bg-background';
const STICKY_RIGHT = 'sticky right-0 z-10 border-l border-border bg-background';

// 펼친 범위 전체(그 달 1일 주 ~ 말일 주, 최대 42일)를 한 번에 조회한다
const loadBoard = async (storeId: number, weekStart: string): Promise<Board> => {
  const { from, to } = boardRange(weekStart);
  const [members, schedules, closed] = await Promise.all([
    getMembers(storeId, 'ACTIVE'),
    getSchedules(storeId, from, to),
    getClosedPeriodsBetween(storeId, from, to),
  ]);
  const rows: Row[] = members.map((m) => ({ memberId: m.memberId, name: m.name, active: true }));
  for (const s of schedules) {
    if (!rows.some((r) => r.memberId === s.memberId)) {
      rows.push({ memberId: s.memberId, name: s.memberName, active: false });
    }
  }
  return { rows, schedules, closed };
};

const rangeLabel = (from: string, to: string) => `${dayLabel(from)} ~ ${dayLabel(to)}`;
/** 좁은 화면용 기간: "12/14 ~ 12/20" (요일 없이) */
const shortRangeLabel = (from: string, to: string) => `${monthDayLabel(from)} ~ ${monthDayLabel(to)}`;

/**
 * 데스크톱 근무표 보기: 직원별(직원 행 × 요일 표, 기본) / 시간대(같은 주를 시간 축으로) / 연간(1~12월 달력).
 * 주소 ?view=staff|time|year. 모바일은 직원별 요일 카드만이고, 연간은 머리 아래 버튼으로 연다
 */
type BoardView = 'staff' | 'time';
type ScheduleView = BoardView | 'year';
const BOARD_VIEWS: CalendarView<ScheduleView>[] = [
  { key: 'staff', label: '직원별' },
  { key: 'time', label: '시간대' },
  { key: 'year', label: '연간' },
];
/** ?view= 값 (주간 보기). 없거나 모르는 값이면 직원별. 연간은 SchedulePage가 먼저 가른다 */
const boardViewOf = (value: string | null): BoardView => (value === 'time' ? 'time' : 'staff');

/** ?view= 바꾸기. 직원별이면 지우고, 연간이 아니면 연도(?year)도 지운다 */
function useSetScheduleView() {
  const [, setParams] = useSearchParams();
  return useCallback((next: ScheduleView, extra: Record<string, string> = {}) => setParams((prev) => {
    const updated = new URLSearchParams(prev);
    if (next === 'staff') updated.delete('view');
    else updated.set('view', next);
    if (next !== 'year') updated.delete('year');
    for (const [key, value] of Object.entries(extra)) updated.set(key, value);
    return updated;
  }, { replace: true }), [setParams]);
}

/**
 * 연간 보기. 날짜를 누르면 그 주 직원별(?week=), 월 이름을 누르면 그 달 범위(?week=&span=month)로.
 * 주간 근무표는 처음 그릴 때 이 값을 한 번 읽고 주소에서 지운다
 */
function YearBoard({ storeId }: { storeId: number }) {
  const wide = useMediaQuery(MD_QUERY, true);
  const setView = useSetScheduleView();
  return (
    <section aria-label="근무표" className="flex flex-col gap-4 rounded-2xl border border-border bg-card p-5 md:p-6">
      <ScheduleYearView storeId={storeId}
        views={wide ? BOARD_VIEWS : undefined} view="year" onViewChange={(next) => setView(next)}
        onBack={wide ? undefined : () => setView('staff')}
        onPickWeek={(date) => setView('staff', { week: weekStartOf(date) })}
        onPickMonth={(month) => setView('staff', { week: firstWeekOf(month), span: 'month' })} />
    </section>
  );
}

/** 그 달의 첫 주 (주는 목요일이 있는 달에 속한다: monthOfWeek와 같은 규칙) */
const firstWeekOf = (month: string) => {
  const start = weekStartOf(`${month}-01`);
  return monthOfWeek(start) === month ? start : addDays(start, 7);
};

/** ?week= (연간 보기에서 고른 날짜). 날짜 모양이 아니면 null */
const weekParamOf = (value: string | null) => (value && /^\d{4}-\d{2}-\d{2}$/.test(value) ? weekStartOf(value) : null);

/** 목록 끝에 닿으면 자동으로 이어 붙이는 최대 주 수. 넘으면 "더 보기" 버튼으로 한 주씩 */
export const AUTO_WEEKS_MAX = 8;

interface WeekData {
  schedules: Schedule[];
  closed: ClosedPeriod[];
}

/** 한 주(월~일)만 불러온다: 그 달 범위를 넘어 이어 붙이는 주 */
const loadWeek = async (storeId: number, weekStart: string): Promise<WeekData> => {
  const to = addDays(weekStart, 6);
  const [schedules, closed] = await Promise.all([getSchedules(storeId, weekStart, to), getClosedPeriodsBetween(storeId, weekStart, to)]);
  return { schedules, closed };
};

/** 처음 불러온 범위(그 달) + 이어 붙인 주들을 한 근무표로. 이어 붙인 주에만 있는 퇴사자도 행으로 */
function mergeBoard(base: Board, extras: Map<string, WeekData>): Board {
  if (extras.size === 0) return base;
  const rows = [...base.rows];
  const schedules = [...base.schedules];
  const closed = [...base.closed];
  for (const week of extras.values()) {
    for (const s of week.schedules) {
      if (schedules.some((x) => x.scheduleId === s.scheduleId)) continue;
      schedules.push(s);
      if (!rows.some((r) => r.memberId === s.memberId)) rows.push({ memberId: s.memberId, name: s.memberName, active: false });
    }
    closed.push(...week.closed);
  }
  return { rows, schedules, closed };
}

function WeeklyBoard({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const today = seoulToday();
  const [params, setParams] = useSearchParams();
  // 연간 보기에서 날짜·월을 골라 왔으면 그 주(그 달 범위)부터, 아니면 이번 주
  const [initialWeek] = useState(() => weekParamOf(params.get('week')));
  const [initialSpanMonth] = useState(() => initialWeek !== null && params.get('span') === 'month');
  const [weekStart, setWeekStart] = useState(() => initialWeek ?? weekStartOf(today));
  // 처음 불러오는 범위: 그 달(boardRange, 최대 6주). 1주/2주/이번 달은 이 안에서 시작 범위를 정한다
  const [base, setBase] = useState<Board | null>(null);
  // 그 달 범위를 넘어 이어 붙인 주 (주 시작일 → 데이터). 이미 받은 주는 다시 요청하지 않는다
  const [extras, setExtras] = useState<Map<string, WeekData>>(() => new Map());
  const [error, setError] = useState<ErrorView | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editing, setEditing] = useState<Editing | null>(null);
  const [copying, setCopying] = useState(false);
  // 시작 범위(사용자 선택, 기억). 주를 옮기면 그 달 마지막 주를 넘지 않게 줄인다
  const [preferredWeeks, setPreferredWeeks] = useState(readExpandedWeeks);
  const [shownWeeks, setShownWeeks] = useState(() => {
    const start = initialWeek ?? weekStartOf(today);
    return initialSpanMonth ? maxExpandWeeks(start) : clampWeeks(readExpandedWeeks(), maxExpandWeeks(start));
  });
  const [loadingMore, setLoadingMore] = useState(false);
  const loadingRef = useRef(false);
  const [announce, setAnnounce] = useState('');
  const sectionRef = useRef<HTMLElement>(null);
  const sentinelRef = useRef<HTMLDivElement>(null);
  // 보기 전환은 데스크톱(md 이상)에서만. 모바일은 늘 요일 카드(WeekCards)라 전환을 숨긴다
  const wide = useMediaQuery(MD_QUERY, true);
  const view = boardViewOf(params.get('view'));
  const setView = useSetScheduleView();

  // 연간 보기에서 넘겨받은 주(?week, ?span)는 한 번만 쓰고 주소에서 지운다 (이후 주 이동과 어긋나지 않게)
  useEffect(() => {
    if (!params.has('week') && !params.has('span')) return;
    setParams((prev) => {
      const updated = new URLSearchParams(prev);
      updated.delete('week');
      updated.delete('span');
      return updated;
    }, { replace: true });
  }, [params, setParams]);

  useEffect(() => {
    let ignore = false;
    loadBoard(storeId, weekStart)
      .then((result) => !ignore && setBase(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setBase({ rows: [], schedules: [], closed: [] });
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, weekStart]);

  const board = base && mergeBoard(base, extras);
  const baseTo = boardRange(weekStart).to;

  // 근무를 바꾼 뒤: 그 달과 이어 붙인 주를 모두 다시 불러온다 (바뀐 내용을 반영해야 해서)
  const reload = useCallback(async () => {
    const weeks = [...extras.keys()];
    const [nextBase, ...nextWeeks] = await Promise.all([loadBoard(storeId, weekStart), ...weeks.map((ws) => loadWeek(storeId, ws))]);
    setBase(nextBase as Board);
    setExtras(new Map(weeks.map((ws, i) => [ws, nextWeeks[i] as WeekData])));
  }, [extras, storeId, weekStart]);

  /** weeks: 보여 줄 주 수. 다른 주로 옮기면 새로 불러오고, 같은 주면(이번 주를 다시 누름) 접기만 한다 */
  const moveWeek = (start: string, weeks = clampWeeks(preferredWeeks, maxExpandWeeks(start))) => {
    setError(null);
    setNotice(null);
    setEditing(null);
    setAnnounce('');
    setShownWeeks(weeks);
    if (start === weekStart) return;
    setBase(null);
    setExtras(new Map());
    setWeekStart(start);
  };

  /** "이번 주": 1주로 접고 근무표 맨 위로 */
  const backToThisWeek = () => {
    moveWeek(weekStartOf(today), 1);
    sectionRef.current?.scrollIntoView?.({ block: 'start' });
  };

  /**
   * 다음 주를 이어 붙인다 (한 번에 1주). 그 달 범위 안이거나 이미 받은 주면 요청 없이 펼치기만 한다.
   * 불러오는 중에는 다시 부르지 않고, 그사이 다른 주로 옮겼으면 결과를 버린다
   */
  const weekStartRef = useRef(weekStart);
  useEffect(() => {
    weekStartRef.current = weekStart;
  }, [weekStart]);
  const appendWeek = useCallback(async () => {
    if (loadingRef.current || base === null) return;
    const next = addDays(weekStart, shownWeeks * 7);
    if (next <= baseTo || extras.has(next)) {
      setShownWeeks(shownWeeks + 1);
      return;
    }
    loadingRef.current = true;
    setLoadingMore(true);
    try {
      const week = await loadWeek(storeId, next);
      if (weekStartRef.current !== weekStart) return;
      setExtras((prev) => new Map(prev).set(next, week));
      setShownWeeks((n) => n + 1);
      setAnnounce(`${monthDayLabel(next)} 주를 불러왔어요`);
    } catch (e) {
      setError(handleError(e));
    } finally {
      loadingRef.current = false;
      setLoadingMore(false);
    }
  }, [base, baseTo, extras, handleError, shownWeeks, storeId, weekStart]);

  // 목록 끝(센티널)이 보이면 다음 주를 자동으로 이어 붙인다. 최대 AUTO_WEEKS_MAX주, 그 뒤엔 "더 보기" 버튼
  const observerSupported = typeof window !== 'undefined' && 'IntersectionObserver' in window;
  const autoMore = observerSupported && shownWeeks < AUTO_WEEKS_MAX;
  const hasRows = (board?.rows.length ?? 0) > 0;
  useEffect(() => {
    const el = sentinelRef.current;
    if (!el || !autoMore || loadingMore) return;
    const observer = new IntersectionObserver(([entry]) => {
      if (entry?.isIntersecting) void appendWeek();
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, [appendWeek, autoMore, loadingMore, hasRows]);

  const copy = async () => {
    if (!(await confirm({
      title: '지난주 근무를 이번 주로 복사할까요?',
      description: '이미 있는 근무와 겹치는 일정은 건너뜁니다.',
      confirmLabel: '복사하기',
    }))) return;
    setError(null);
    setNotice(null);
    setCopying(true);
    try {
      const result = await copyPreviousWeek(storeId, weekStart);
      setNotice(`${result.createdCount}건 복사했어요.${result.skippedCount > 0 ? ` (겹치거나 퇴사한 ${terms.member}의 일정 ${result.skippedCount}건 제외)` : ''}`);
      await reload();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setCopying(false);
    }
  };

  const maxWeeks = maxExpandWeeks(weekStart);
  /** 1주/2주/이번 달: 시작 범위(그 달 안)를 정하고 기억한다 */
  const changeWeeks = (weeks: number) => {
    const next = clampWeeks(weeks, maxWeeks);
    setPreferredWeeks(next);
    writeExpandedWeeks(next);
    setShownWeeks(next);
  };

  const renderedWeekStarts = expandedWeekStarts(weekStart, shownWeeks);
  const shownLastDay = addDays(weekStart, shownWeeks * 7 - 1);

  const activeRows = board?.rows.filter((r) => r.active) ?? [];
  const isLocked = (date: string) => isClosedDate(date, board?.closed ?? []);
  const shownDates = renderedWeekStarts.flatMap(weekDates);
  const openDates = shownDates.filter((d) => !isLocked(d));
  // 대상 주(맨 위 주)에 마감된 날이 하루라도 있으면 서버가 복사 전체를 거절한다
  const weekHasLock = weekDates(weekStart).some(isLocked);
  const month = monthOfWeek(weekStart);

  // 칸마다 팝오버를 두고, 열린 것은 editing 하나뿐이다
  const editorFor = (target: Editing, trigger: React.ReactElement) => (
    <EditorPopover open={editing !== null && editingKey(editing) === editingKey(target)}
      onOpenChange={(open) => {
        setError(null);
        setEditing(open ? target : null);
      }}
      trigger={trigger}>
      <ScheduleEditor storeId={storeId} editing={target} rows={activeRows} dates={openDates}
        defaultDate={openDates.includes(today) ? today : (openDates[0] ?? weekStart)}
        onClose={() => setEditing(null)}
        onSaved={async () => { setEditing(null); await reload(); }}
        onStale={async (message) => {
          // 다른 사람이 방금 담당자를 바꿨다(W013): 팝오버를 닫고 안내한 뒤 근무표를 다시 불러온다
          setEditing(null);
          setError({ message, details: [] });
          await reload();
        }} />
    </EditorPopover>
  );

  // 머리(CalendarHeader): 가운데 [◀] 기간 [▶] + "이번 주", 왼쪽 직원별/시간대(데스크톱), 오른쪽 지난주 복사·근무 추가.
  // lg 미만에서는 기간을 요일 없이 짧게, 버튼 아이콘을 숨겨 320px·768px에서도 버튼 둘이 한 줄에 들어오게 한다
  const toolbar = (
    <CalendarHeader testId="schedule-toolbar"
      title={<span data-testid="board-range">
        <span className="hidden lg:inline">{rangeLabel(weekStart, shownLastDay)}</span>
        <span className="lg:hidden">{shortRangeLabel(weekStart, shownLastDay)}</span>
      </span>}
      prevLabel="이전 주" nextLabel="다음 주" todayLabel="이번 주"
      onPrev={() => moveWeek(addDays(weekStart, -7))} onNext={() => moveWeek(addDays(weekStart, 7))}
      onToday={backToThisWeek}
      views={wide ? BOARD_VIEWS : undefined} view={view} onViewChange={setView} viewsLabel="근무표 보기"
      actions={(
        <>
          <button type="button" disabled={copying || board === null || weekHasLock}
            title={weekHasLock ? '근태가 마감된 날이 있는 주에는 복사할 수 없어요' : undefined}
            className={`${buttonStyles.secondary} flex items-center gap-1.5 whitespace-nowrap max-sm:px-3`} onClick={copy}>
            <Copy className="h-4 w-4 max-lg:hidden" /> {copying ? '복사 중...' : '지난주 복사'}
          </button>
          {activeRows.length > 0 && openDates.length > 0 && editorFor({ mode: 'new' }, (
            <button type="button" className={`${buttonStyles.primarySmall} flex items-center gap-1.5 whitespace-nowrap max-sm:px-3`}>
              <Plus className="h-4 w-4 max-lg:hidden" /> 근무 추가
            </button>
          ))}
        </>
      )} />
  );

  const expandOptions = [
    { label: '1주', weeks: 1, pressed: shownWeeks === 1 },
    { label: '2주', weeks: 2, pressed: shownWeeks === 2 },
    { label: '이번 달', weeks: maxWeeks, pressed: shownWeeks === maxWeeks && maxWeeks > 2 },
  ];

  return (
    <section ref={sectionRef} aria-label="근무표" className="flex scroll-mt-6 flex-col gap-4 rounded-2xl border border-border bg-card p-5 md:p-6">
      {toolbar}
      {/* 모바일: 주간 보기 전환은 숨긴 그대로, 연간 보기만 따로 연다 */}
      {!wide && (
        <button type="button" data-testid="open-year-view" className={`${buttonStyles.secondary} self-center`} onClick={() => setView('year')}>
          연간 보기
        </button>
      )}
      <div className="flex flex-col gap-4">
        {confirmDialog}
        {notice && <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>}
        <FormError message={error?.message} details={error?.details} />
        {/* 자동으로 이어 붙인 주를 화면 읽기 프로그램에 한 번 알린다 */}
        <p aria-live="polite" data-testid="week-announce" className="sr-only">{announce}</p>
        {board === null && <LoadingBlock />}
        {board?.rows.length === 0 && (
          <EmptyState illustration={EmptyRoster} title={`근무 중인 ${josa(terms.member, '이')} 없어요`}
            description={`${terms.member}을 초대하고 승인하면 근무표를 짤 수 있어요.`}
            action={<Link to={`/stores/${storeId}/manage#invitation`} className={buttonStyles.primarySmall}>초대 코드 만들기</Link>} />
        )}
        {board && board.rows.length > 0 && (
          <>
            {/* 1주/2주/이번 달: 시작 범위. 그 아래로는 목록 끝에 닿으면 한 주씩 이어 붙는다 */}
            <div className="flex justify-end">
              <div role="group" aria-label="펼칠 주 수" className="flex gap-0.5 rounded-xl bg-foreground/5 p-0.5">
                {expandOptions.map((o) => (
                  <button key={o.label} type="button" aria-pressed={o.pressed} disabled={o.weeks > maxWeeks}
                    onClick={() => changeWeeks(o.weeks)}
                    className={`rounded-lg px-2.5 py-1 text-xs font-medium transition-colors disabled:opacity-40 ${
                      o.pressed ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
                    }`}>
                    {o.label}
                  </button>
                ))}
              </div>
            </div>

            {/* 가로 스크롤은 모든 주가 함께 (sticky 이름·합계 열이 그대로 동작한다) */}
            <div className="overflow-x-auto">
              <div data-testid="board-weeks" className="flex flex-col gap-6">
                {renderedWeekStarts.map((ws) => (
                  <section key={ws} data-testid="board-week" data-week={ws} aria-label={`${rangeLabel(ws, addDays(ws, 6))} 근무표`}>
                    {renderedWeekStarts.length > 1 && (
                      <h3 data-testid="week-range" className="sticky left-0 mb-1 w-fit text-sm font-semibold tabular-nums text-muted-foreground">
                        {rangeLabel(ws, addDays(ws, 6))}
                      </h3>
                    )}
                    <WeekView dates={weekDates(ws)} board={board} today={today} isLocked={isLocked} editorFor={editorFor} view={view} />
                  </section>
                ))}
                {loadingMore && (
                  <div data-testid="week-loading" aria-busy="true" className="flex flex-col gap-2">
                    <span className="sr-only">다음 주 불러오는 중</span>
                    <Skeleton className="h-4 w-40" />
                    <Skeleton className="h-40 w-full" />
                  </div>
                )}
              </div>
            </div>

            {/* 목록 끝: 보이면 다음 주를 자동으로 이어 붙인다 (최대 AUTO_WEEKS_MAX주). 그 뒤엔 버튼으로 한 주씩 */}
            {autoMore && <div ref={sentinelRef} data-testid="week-sentinel" aria-hidden className="h-px" />}
            {!autoMore && (
              <button type="button" data-testid="load-more-week" disabled={loadingMore} onClick={() => void appendWeek()}
                className={`${buttonStyles.secondary} flex items-center gap-1 self-center whitespace-nowrap`}>
                <ChevronDown className="h-4 w-4" /> 다음 주 더 보기
              </button>
            )}

            {shownWeeks > 1 && (
              <section data-testid="month-totals" className="flex flex-col gap-2 rounded-2xl border border-border p-4">
                <h3 className="text-sm font-semibold">
                  {monthLabel(month)} 합계 <span className="font-normal text-muted-foreground">· 휴게 제외 실근무, {monthLabel(month)} 1일 ~ 말일</span>
                </h3>
                {/* 이름 바로 옆에 시간: "박직원 120시간 · 최직원 80시간 30분" 처럼 짧게 이어지는 목록 */}
                <ul className="flex flex-wrap gap-x-5 gap-y-1.5 text-sm">
                  {board.rows.map((row) => (
                    <li key={row.memberId} data-testid="month-total" className="flex items-baseline gap-1.5 whitespace-nowrap">
                      <span>{row.name}{!row.active && <span className="ml-1 text-xs text-muted-foreground">퇴사</span>}</span>
                      <span className="font-semibold tabular-nums">{hoursLabel(monthWorkMinutes(board.schedules, row.memberId, month))}</span>
                    </li>
                  ))}
                </ul>
              </section>
            )}
          </>
        )}
      </div>
    </section>
  );
}

interface WeekProps {
  dates: string[];
  board: Board;
  today: string;
  isLocked: (date: string) => boolean;
  editorFor: (target: Editing, trigger: React.ReactElement) => React.ReactElement;
}

/**
 * 한 주 근무표: md(768px) 이상은 직원별 표(기본) 또는 시간대 보기, 그보다 좁으면 요일별 카드 (설계 3.5).
 * useMediaQuery는 첫 렌더부터 실제 화면 폭을 읽어 표 → 카드 깜빡임이 없다. matchMedia가 없으면(서버 렌더) 표
 */
export function WeekView({ view = 'staff', ...props }: WeekProps & { view?: BoardView }) {
  const wide = useMediaQuery(MD_QUERY, true);
  if (!wide) return <WeekCards {...props} />;
  return view === 'time' ? <WeekTimeView {...props} /> : <WeekTable {...props} />;
}

interface ShiftBlock extends TimeBlock {
  schedule: Schedule;
  row: Row;
  /** 직원별 색 번호 (같은 직원은 같은 색 계열) */
  tone: number;
}

/**
 * 직원별 블록 색. 같은 직원은 같은 색 계열이고, 색만으로 구분하지 않도록 이름을 항상 블록 첫 줄에 쓴다.
 * 대타 구하는 중이면 주황 테두리 + "대타 구함" 글자
 */
const MEMBER_TONES = [
  'bg-violet-500/15 text-violet-800 hover:bg-violet-500/25 dark:text-violet-200',
  'bg-sky-500/15 text-sky-800 hover:bg-sky-500/25 dark:text-sky-200',
  'bg-emerald-500/15 text-emerald-800 hover:bg-emerald-500/25 dark:text-emerald-200',
  'bg-rose-500/15 text-rose-800 hover:bg-rose-500/25 dark:text-rose-200',
  'bg-indigo-500/15 text-indigo-800 hover:bg-indigo-500/25 dark:text-indigo-200',
  'bg-teal-500/15 text-teal-800 hover:bg-teal-500/25 dark:text-teal-200',
];

/** 겹침이 이만큼 이상이면 블록이 좁아 이름만 보이고 시간은 title·aria-label로 */
const COMPACT_LANES = 3;

/**
 * 시간대 보기: 같은 주를 시간 축(WeekTimeGrid)으로. 블록은 표와 같은 editorFor로 수정, 마감된 날은 표와 같이 막는다.
 * 빈 칸을 누르면 그 날짜로 "근무 추가"(직원 고름). 야간 근무는 시작한 날 24시까지 그리고 "익일 02:00"으로 적는다.
 * 처음 열 때: 이번 주면 지금 시각 근처, 아니면 가장 이른 일정 1시간 전으로 스크롤 (initialScrollMinute)
 */
export function WeekTimeView({ dates, board, today, isLocked, editorFor, nowMin }: WeekProps & {
  /** 지금 시각(분, 서울). 테스트에서 고정할 수 있게 받는다 */
  nowMin?: number;
}) {
  const rowOf = new Map(board.rows.map((r) => [r.memberId, r]));
  const toneOf = new Map(board.rows.map((r, i) => [r.memberId, i % MEMBER_TONES.length]));
  const canAddAny = board.rows.some((r) => r.active);
  const blocks: ShiftBlock[] = board.schedules
    .filter((s) => dates.includes(businessDate(s.startAt)) && rowOf.has(s.memberId))
    .map((s) => ({
      id: s.scheduleId,
      columnKey: businessDate(s.startAt),
      startMin: minutesOf(s.startAt),
      endMin: businessDate(s.endAt) !== businessDate(s.startAt) ? DAY_MINUTES : minutesOf(s.endAt),
      schedule: s,
      row: rowOf.get(s.memberId)!,
      tone: toneOf.get(s.memberId) ?? 0,
    }));
  const columns: TimeGridColumn[] = dates.map((date) => ({
    key: date, label: dayLabel(date), highlight: date === today, locked: isLocked(date),
  }));
  const { startHour, endHour } = hourRange(blocks);
  const scrollToMinute = initialScrollMinute({
    thisWeek: dates.includes(today), nowMin: nowMin ?? minutesOf(seoulNow()), blocks, startHour, endHour,
  });

  return (
    <WeekTimeGrid label={`${rangeLabel(dates[0], dates[dates.length - 1])} 시간대 근무표`} columns={columns} items={blocks}
      scrollToMinute={scrollToMinute}
      renderSlot={(date, hour) => (!isLocked(date) && canAddAny ? editorFor({ mode: 'new', date, slot: `-${hour}` }, (
        <button type="button" aria-label={`${dayLabel(date)} ${String(hour).padStart(2, '0')}시 근무 추가`}
          className="h-full w-full hover:bg-violet-500/5 focus-visible:bg-violet-500/5 data-[state=open]:bg-violet-500/10" />
      )) : null)}
      renderBlock={({ schedule: s, row, tone }, { lanes }) => {
        const swapText = swapChipLabel(s.swap);
        const time = shiftLabel(s.startAt, s.endAt);
        const label = `${row.name} ${dayLabel(businessDate(s.startAt))} ${scheduleLabel(s)}${swapText ? ` ${swapText}` : ''}`;
        const compact = lanes >= COMPACT_LANES;
        // 1줄 이름(좁아도 앞 글자가 잘리지 않게 말줄임 없이 자른다), 2줄 시간. 좁으면 이름만.
        // 글자는 블록 위쪽에 붙여(sticky) 스크롤로 블록 시작이 가려져도(긴 근무·야간 근무) 이름이 보이게
        const body = (
          <span data-testid="block-text" className="sticky top-0 flex flex-col">
            <span data-testid="block-name" className="min-w-[2em] overflow-hidden whitespace-nowrap font-semibold">
              {row.name}{!row.active && <span className="ml-1 font-normal">퇴사</span>}
            </span>
            {!compact && <span data-testid="block-time" className="truncate tabular-nums">{time}</span>}
            {swapText && !compact && <span data-testid="swap-chip" className="truncate font-semibold text-amber-700 dark:text-amber-400">{swapText}</span>}
          </span>
        );
        // overflow-clip: 넘치는 글자는 자르되 스크롤 영역을 만들지 않아 안쪽 sticky가 시간 칸 스크롤을 따라간다
        const base = 'flex h-full w-full flex-col overflow-clip rounded-lg px-1 py-1 text-left text-xs leading-tight';
        const title = `${row.name} ${time}${swapText ? ` · ${swapText}` : ''}`;
        if (isLocked(businessDate(s.startAt))) {
          return (
            <button type="button" disabled title={title} aria-label={`${label} 근태 마감됨`} className={`${base} bg-foreground/5 text-muted-foreground`}>
              {body}
            </button>
          );
        }
        return editorFor({ mode: 'edit', row, schedule: s }, (
          <button type="button" title={title} aria-label={`${label} 수정`} data-tone={tone}
            className={`${base} ${MEMBER_TONES[tone]} data-[state=open]:ring-2 data-[state=open]:ring-violet-400 ${
              s.swap?.status === 'OPEN' ? 'ring-1 ring-inset ring-amber-400' : ''
            }`}>
            {body}
          </button>
        ));
      }} />
  );
}

/**
 * 모바일 근무표: 요일마다 카드 한 장(날짜·마감 자물쇠, 그날 근무, 근무 추가) + 맨 아래 주간 합계.
 * 추가·수정은 표와 같은 editorFor, 마감된 날은 표와 같이 누를 수 없다
 */
export function WeekCards({ dates, board, today, isLocked, editorFor }: WeekProps) {
  const weekStart = dates[0];
  const rowOf = new Map(board.rows.map((r) => [r.memberId, r]));
  const canAddAny = board.rows.some((r) => r.active);
  return (
    <div className="flex flex-col gap-3" data-testid="week-cards">
      <ul className="flex flex-col gap-3">
        {dates.map((date) => {
          const locked = isLocked(date);
          const day = board.schedules
            .filter((s) => businessDate(s.startAt) === date && rowOf.has(s.memberId))
            .sort((a, b) => a.startAt.localeCompare(b.startAt));
          return (
            <li key={date} data-testid="day-card"
              className={`flex flex-col gap-2 rounded-2xl border p-3 ${date === today ? 'border-violet-300 dark:border-violet-800' : 'border-border'} ${locked ? 'bg-foreground/[0.03]' : ''}`}>
              <h4 className={`flex items-center gap-1 text-sm font-semibold ${date === today ? 'text-violet-600' : ''}`}>
                {dayLabel(date)}
                {date === today && <span className="text-xs font-medium">· 오늘</span>}
                {locked && <Lock data-testid="day-locked" aria-label="근태 마감됨" className="h-3.5 w-3.5 text-muted-foreground" />}
              </h4>
              {day.length === 0 && <p className="text-xs text-muted-foreground">근무 없음</p>}
              {day.length > 0 && (
                <ul className="flex flex-col gap-1.5">
                  {day.map((s) => {
                    const row = rowOf.get(s.memberId)!;
                    const swapText = swapChipLabel(s.swap);
                    const label = `${row.name} ${dayLabel(date)} ${scheduleLabel(s)}${swapText ? ` ${swapText}` : ''}`;
                    const body = (
                      <>
                        <span className="font-medium text-foreground">{row.name}{!row.active && <span className="ml-1 text-xs font-normal text-muted-foreground">퇴사</span>}</span>
                        <span className="tabular-nums">{scheduleLabel(s)}</span>
                        {swapText && <span data-testid="swap-chip" className="text-xs font-semibold text-amber-700 dark:text-amber-400">{swapText}</span>}
                      </>
                    );
                    return (
                      <li key={s.scheduleId}>
                        {locked ? (
                          <button type="button" disabled aria-label={`${label} 근태 마감됨`}
                            className="flex w-full flex-wrap items-center gap-x-2 gap-y-0.5 rounded-xl bg-foreground/5 px-3 py-2 text-left text-sm text-muted-foreground">
                            <Lock className="h-3 w-3 shrink-0" />{body}
                          </button>
                        ) : editorFor({ mode: 'edit', row, schedule: s }, (
                          <button type="button" aria-label={`${label} 수정`}
                            className={`flex w-full flex-wrap items-center gap-x-2 gap-y-0.5 rounded-xl px-3 py-2 text-left text-sm text-violet-700 data-[state=open]:ring-2 data-[state=open]:ring-violet-400 dark:text-violet-300 ${
                              s.swap?.status === 'OPEN' ? 'bg-amber-500/10 ring-1 ring-inset ring-amber-400/60' : 'bg-violet-500/10'
                            }`}>
                            {body}
                          </button>
                        ))}
                      </li>
                    );
                  })}
                </ul>
              )}
              {!locked && canAddAny && editorFor({ mode: 'new', date }, (
                <button type="button" aria-label={`${dayLabel(date)} 근무 추가`}
                  className="flex items-center gap-1 self-start rounded-xl px-2 py-1 text-xs font-medium text-violet-600 hover:bg-violet-500/5">
                  <Plus className="h-3.5 w-3.5" /> 근무 추가
                </button>
              ))}
            </li>
          );
        })}
      </ul>
      <section aria-label="주간 합계" className="flex flex-col gap-1.5 rounded-2xl border border-border p-3 text-sm">
        <h4 className="font-semibold">주간 합계 <span className="text-xs font-normal text-muted-foreground">· 휴게 제외 실근무, 15시간 이상이면 주휴 대상</span></h4>
        <ul className="flex flex-col gap-1">
          {board.rows.map((row) => {
            const weekly = weekWorkMinutes(board.schedules, row.memberId, weekStart);
            return (
              <li key={row.memberId} data-testid="weekly-total-card" className="flex items-center justify-between gap-2">
                <span>{row.name}{!row.active && <span className="ml-1 text-xs text-muted-foreground">퇴사</span>}</span>
                <span className="flex items-center gap-1.5">
                  {isWeeklyHolidayAllowanceEligible(weekly) && (
                    <span className="rounded-full bg-emerald-500/10 px-2 py-0.5 text-xs font-medium text-emerald-600">주휴 대상</span>
                  )}
                  <span className="font-medium tabular-nums">{hoursLabel(weekly)}</span>
                </span>
              </li>
            );
          })}
        </ul>
      </section>
    </div>
  );
}

/** 한 주(월~일) 근무표. 펼친 모든 주가 같은 표를 쓴다: 마감 자물쇠, 오늘 강조, 칸 클릭으로 추가·수정 */
export function WeekTable({ dates, board, today, isLocked, editorFor }: WeekProps) {
  const terms = useOrgTerms();
  const weekStart = dates[0];
  return (
    // 모바일은 기존처럼 넓게 두고 가로 스크롤, 데스크톱은 1440px 화면(패널 약 1050px)에 스크롤 없이 들어가는 폭.
    // 그보다 좁은 창에서만 스크롤이 생기고, 이름·합계 열은 고정된다
    // 둥근 카드 테두리 + 가는 구분선 (달력 보기와 같은 모양). overflow를 자르지 않아 sticky 열이 그대로 동작한다
    <div data-testid="week-table" className="rounded-2xl border border-border">
    <table className="w-full min-w-[64rem] table-fixed border-collapse text-sm sm:min-w-[50rem]">
      <thead>
        <tr className="border-b border-border">
          <th className={`w-24 p-2 text-left font-medium text-muted-foreground ${STICKY_LEFT}`}>{terms.member}</th>
          {dates.map((date) => (
            <th key={date} data-testid="week-table-day" className={`p-2 text-center font-medium ${date === today ? 'text-violet-600' : 'text-muted-foreground'}`}>
              <span className="flex items-center justify-center gap-1">
                {dayLabel(date)}
                {isLocked(date) && <Lock data-testid="day-locked" aria-label="근태 마감됨" className="h-3.5 w-3.5" />}
              </span>
            </th>
          ))}
          <th data-testid="week-table-total" className={`w-24 p-2 text-center font-medium text-muted-foreground ${STICKY_RIGHT}`}
            title="휴게시간을 뺀 실근무 시간. 주 15시간 이상이면 주휴수당 대상 (주마다 따로 판단)">
            주간 합계
          </th>
        </tr>
      </thead>
      <tbody>
        {board.rows.map((row) => {
          const weekly = weekWorkMinutes(board.schedules, row.memberId, weekStart);
          return (
            <tr key={row.memberId} data-testid="schedule-row" className="border-t border-border align-top">
              <td className={`p-2 align-middle font-medium ${STICKY_LEFT}`}>
                <span className="flex items-center gap-1.5 truncate">
                  <span className="truncate">{row.name}</span>
                  {!row.active && <span className="shrink-0 text-xs font-normal text-muted-foreground">퇴사</span>}
                </span>
              </td>
              {dates.map((date) => {
                const daySchedules = board.schedules.filter((s) => s.memberId === row.memberId && businessDate(s.startAt) === date);
                const addLabel = `${row.name} ${dayLabel(date)} 근무 추가`;
                const locked = isLocked(date);
                const canAdd = row.active && !locked;
                return (
                  <td key={date} className={`p-1.5 ${locked ? 'bg-foreground/[0.03]' : ''}`}>
                    {/* 칸 안의 모든 요소는 같은 높이(SIZE.cell)로 맞춰, 근무 1건인 행과 빈 행의 높이가 같다 */}
                    <div className="group/cell relative flex flex-col gap-1">
                      {daySchedules.length === 0 && canAdd && editorFor({ mode: 'create', row, date }, (
                        <button type="button" aria-label={addLabel}
                          className={`group/add flex ${SIZE.cell} w-full items-center justify-center gap-1 rounded-xl border border-dashed border-transparent ${SIZE.time} font-medium text-muted-foreground/40 transition-colors hover:border-violet-400/70 hover:bg-violet-500/5 hover:text-violet-600 focus-visible:border-violet-400/70 focus-visible:text-violet-600 data-[state=open]:border-violet-400/70 data-[state=open]:text-violet-600`}>
                          <Plus className="h-3.5 w-3.5" />
                          <span className="hidden group-hover/add:inline group-focus-visible/add:inline group-data-[state=open]/add:inline">추가</span>
                        </button>
                      ))}
                      {daySchedules.length === 0 && !canAdd && <div className={SIZE.cell} />}
                      {daySchedules.map((s) => {
                        const { start, end } = shiftTimes(s.startAt, s.endAt);
                        const overnight = businessDate(s.endAt) !== date;
                        const rest = breakLabel(s.breakMinutes);
                        const swapText = swapChipLabel(s.swap);
                        if (locked) {
                          // 마감된 날: 같은 모양이지만 누를 수 없다
                          return (
                            <button key={s.scheduleId} type="button" disabled title={`${scheduleLabel(s)}${swapText ? ` · ${swapText}` : ''} · 근태 마감됨`}
                              aria-label={`${row.name} ${dayLabel(date)} ${scheduleLabel(s)}${swapText ? ` ${swapText}` : ''} 근태 마감됨`}
                              className={`flex ${SIZE.cell} w-full items-center justify-center gap-1 overflow-hidden rounded-xl bg-foreground/5 px-1.5 text-center ${SIZE.time} font-medium tabular-nums text-muted-foreground`}>
                              <Lock className="h-3 w-3 shrink-0" />
                              <span className="truncate">
                                {start}–{end}{overnight && <sup className={`ml-0.5 ${SIZE.sub}`}>+1</sup>}
                              </span>
                            </button>
                          );
                        }
                        return (
                          <div key={s.scheduleId}>
                            {editorFor({ mode: 'edit', row, schedule: s }, (
                              // 칩이 칸 너비를 다 쓰고, 칩 자체를 컨테이너로 삼아 좁을수록 시간 글자를 줄인다
                              <button type="button" title={swapText ? `${scheduleLabel(s)} · ${swapText}` : scheduleLabel(s)}
                                aria-label={`${row.name} ${dayLabel(date)} ${scheduleLabel(s)}${swapText ? ` ${swapText}` : ''} 수정`}
                                className={`@container flex ${SIZE.cell} w-full flex-col items-center justify-center overflow-hidden rounded-xl px-1.5 text-center font-medium leading-tight tabular-nums text-violet-700 data-[state=open]:ring-2 data-[state=open]:ring-violet-400 dark:text-violet-300 ${
                                  s.swap?.status === 'OPEN'
                                    ? 'bg-amber-500/10 ring-1 ring-inset ring-amber-400/60 hover:bg-amber-500/20'
                                    : 'bg-violet-500/10 hover:bg-violet-500/20'
                                }`}>
                                {/* overflow-hidden: 글자가 칸을 넘쳐 표 전체에 가로 스크롤이 생기지 않게 한다 */}
                                <span className={`whitespace-nowrap ${SIZE.time}`}>
                                  {start}–{end}
                                  {overnight && <sup className={`ml-0.5 ${SIZE.sub} text-violet-500`}>+1</sup>}
                                </span>
                                {/* 대타 표시·휴게시간은 칩 안 둘째 줄. 칩 높이는 그대로라 행 높이가 변하지 않는다 */}
                                {swapText && (
                                  <span data-testid="swap-chip" className={`truncate ${SIZE.sub} font-semibold ${
                                    s.swap?.status === 'OPEN' ? 'text-amber-700 dark:text-amber-400' : 'text-violet-600'
                                  }`}>
                                    {swapText}
                                  </span>
                                )}
                                {!swapText && rest && <span className={`truncate ${SIZE.sub} font-normal text-violet-500`}>{rest}</span>}
                              </button>
                            ))}
                          </div>
                        );
                      })}
                      {/* 분할 근무 추가: 칸에 마우스를 올리면 첫 칩 오른쪽 위 모서리에 겹쳐 보인다.
                          마우스가 없는 기기에서는 숨기고 상단 "근무 추가" 버튼을 쓴다 */}
                      {daySchedules.length > 0 && canAdd && editorFor({ mode: 'create', row, date }, (
                        <button type="button" aria-label={addLabel}
                          className="absolute -right-1 -top-1 flex h-5 w-5 items-center justify-center rounded-full border border-violet-300 bg-background text-violet-600 opacity-0 shadow-sm transition-opacity hover:bg-violet-50 group-hover/cell:opacity-100 focus-visible:opacity-100 data-[state=open]:opacity-100 dark:border-violet-700 dark:hover:bg-violet-950 [@media(hover:none)]:hidden">
                          <Plus className="h-3 w-3" />
                        </button>
                      ))}
                    </div>
                  </td>
                );
              })}
              <td className={`p-2 align-middle ${STICKY_RIGHT}`}>
                {/* 주휴는 주마다 따로 판단. 배지는 합계 시간 아래 줄 */}
                <div className="flex flex-col items-center gap-1 whitespace-nowrap">
                  <span data-testid="weekly-total" className="font-medium tabular-nums">{hoursLabel(weekly)}</span>
                  {isWeeklyHolidayAllowanceEligible(weekly) && (
                    <span className="rounded-full bg-emerald-500/10 px-2 py-0.5 text-xs font-medium text-emerald-600">
                      주휴 대상
                    </span>
                  )}
                </div>
              </td>
            </tr>
          );
        })}
      </tbody>
    </table>
    </div>
  );
}

const editingKey = (editing: Editing) => {
  if (editing.mode === 'new') return `new${editing.date ?? ''}${editing.slot ?? ''}`;
  return editing.mode === 'edit' ? `e${editing.schedule.scheduleId}` : `c${editing.row.memberId}-${editing.date}`;
};

// 누른 칸 바로 아래(공간이 없으면 반대쪽)에 뜨는 편집 팝오버. 바깥을 누르거나 Esc로 닫힌다
function EditorPopover({ open, onOpenChange, trigger, children }: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  trigger: React.ReactElement;
  children: React.ReactNode;
}) {
  return (
    <Popover.Root open={open} onOpenChange={onOpenChange}>
      <Popover.Trigger asChild>{trigger}</Popover.Trigger>
      <Popover.Portal>
        <Popover.Content side="bottom" align="start" sideOffset={6} collisionPadding={16}
          className="z-50 max-h-[var(--radix-popover-content-available-height)] w-80 max-w-[calc(100vw-2rem)] overflow-y-auto rounded-3xl border border-border bg-popover p-5 text-popover-foreground shadow-xl">
          {children}
        </Popover.Content>
      </Popover.Portal>
    </Popover.Root>
  );
}

function ScheduleEditor({ storeId, editing, rows, dates, defaultDate, onClose, onSaved, onStale }: {
  storeId: number;
  editing: Editing;
  /** 상단 "근무 추가"에서 고를 수 있는 직원(ACTIVE)과 이번 주 날짜 */
  rows: Row[];
  dates: string[];
  defaultDate: string;
  onClose: () => void;
  onSaved: () => Promise<void>;
  /** 일정이 방금 바뀌었을 때(W013). 안내 문구를 넘긴다 */
  onStale: (message: string) => Promise<void>;
}) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const initial = editing.mode === 'edit'
    ? shiftTimes(editing.schedule.startAt, editing.schedule.endAt)
    : { start: '09:00', end: '18:00' };
  const [memberId, setMemberId] = useState(() => {
    if (editing.mode === 'new') return rows[0]?.memberId ?? 0;
    return editing.row.memberId;
  });
  const [date, setDate] = useState(() => {
    if (editing.mode === 'new') return editing.date ?? defaultDate;
    return editing.mode === 'edit' ? businessDate(editing.schedule.startAt) : editing.date;
  });
  const [start, setStart] = useState(initial.start);
  const [end, setEnd] = useState(initial.end);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const overnight = end <= start;
  const range = toShiftRange(date, start, end);
  const length = shiftMinutes(range.startAt, range.endAt);
  const legalMinimum = legalMinimumBreakMinutes(length);
  // 휴게시간은 근무 길이보다 짧아야 한다 (서버와 같은 규칙)
  const typedBreak = useNumberField(editing.mode === 'edit' ? editing.schedule.breakMinutes : legalMinimum,
    { min: 0, max: Math.max(0, length - 1), unit: '분' });
  // 새 근무에서 직접 고치지 않았으면 근무 길이에 따른 법정 최소 휴게시간을 따라간다. 기존 근무 수정은 그 값을 유지
  const breakField = editing.mode !== 'edit' && !typedBreak.edited
    ? { ...typedBreak, text: String(legalMinimum), value: legalMinimum, error: null }
    : typedBreak;
  const breakMinutes = breakField.value ?? 0;
  // 실근무(근무 길이 - 휴게) 기준으로 판정. 예: 09:00~17:00에 휴게 30분이면 실근무 7.5시간이라 적법
  const belowLegal = isBreakBelowLegalMinimum(length, breakMinutes);

  const run = async (action: () => Promise<unknown>) => {
    setError(null);
    setBusy(true);
    try {
      await action();
      await onSaved();
    } catch (e) {
      if (e instanceof ApiError && e.code === SCHEDULE_CHANGED_CODE) {
        await onStale(toErrorView(e).message);
        return;
      }
      setError(handleError(e));
      setBusy(false);
    }
  };

  const save = () => {
    if (breakField.error) return;
    const input = { ...range, breakMinutes };
    return run(() => editing.mode === 'edit'
      ? updateSchedule(storeId, editing.schedule.scheduleId, input)
      : createSchedule(storeId, memberId, input));
  };

  const remove = async () => {
    if (editing.mode !== 'edit') return;
    if (!(await confirm({
      title: '이 근무를 삭제할까요?',
      description: `${editing.row.name} · ${scheduleLabel(editing.schedule)}`,
      confirmLabel: '삭제',
      danger: true,
    }))) return;
    return run(() => deleteSchedule(storeId, editing.schedule.scheduleId));
  };

  return (
    <div className="flex flex-col gap-4">
      {confirmDialog}
      <h3 className="font-semibold">
        {editing.mode === 'new'
          ? '근무 추가'
          : `${editing.row.name} · ${dayLabel(date)} ${editing.mode === 'edit' ? '근무 수정' : '근무 추가'}`}
      </h3>
      {editing.mode === 'new' && (
        <div className="grid grid-cols-2 gap-3">
          <SelectField id="shift-member" label={terms.member} value={String(memberId)} onChange={(v) => setMemberId(Number(v))}
            options={rows.map((r) => ({ value: String(r.memberId), label: r.name }))} />
          <SelectField id="shift-date" label="날짜" value={date} onChange={setDate}
            options={dates.map((d) => ({ value: d, label: dayLabel(d) }))} />
        </div>
      )}
      <form className="flex flex-col gap-4" onSubmit={(e) => { e.preventDefault(); void save(); }}>
        <div className="flex flex-wrap items-end gap-3">
          <TimeField id="shift-start" label="시작" value={start} onChange={setStart} />
          <span className="pb-3 text-muted-foreground">~</span>
          <TimeField id="shift-end" label={overnight ? '종료 (익일)' : '종료'} value={end} onChange={setEnd} />
        </div>
        {overnight && <p className="text-sm text-muted-foreground">종료 시각이 시작보다 이르면 다음 날 종료되는 야간 근무로 저장돼요.</p>}
        <div className="flex flex-col gap-1">
          <label htmlFor="shift-break" className="text-sm font-medium text-muted-foreground">휴게시간 (분)</label>
          <div className="flex items-center gap-3">
            <NumberInput id="shift-break" field={breakField}
              className="w-24 rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm tabular-nums focus:border-violet-400/70 focus:outline-none" />
            <span data-testid="work-time" className="text-sm text-muted-foreground">
              실근무 <span className="font-medium text-foreground">{hoursLabel(Math.max(0, length - breakMinutes))}</span>
            </span>
          </div>
          <NumberFieldError id="shift-break" field={breakField} />
        </div>
        {belowLegal && !breakField.error && (
          <p role="alert" className="rounded-2xl bg-amber-500/10 px-3 py-2 text-sm text-amber-700 dark:text-amber-400">
            실근무 {hoursLabel(length - breakMinutes)}에는 휴게 {hoursLabel(requiredBreakForWork(length - breakMinutes))} 이상이 필요해요
            (근로기준법 제54조: 실근무 4시간 이상 30분, 8시간 이상 1시간). 저장은 할 수 있어요.
            <button type="button" className="ml-1 font-medium underline" onClick={() => typedBreak.set(legalMinimum)}>
              {hoursLabel(legalMinimum)}로 맞추기
            </button>
          </p>
        )}
        <FormError message={error?.message} details={error?.details} />
        <div className="flex flex-wrap gap-2">
          <button type="submit" disabled={busy || breakField.error !== null} className={buttonStyles.primarySmall}>{busy ? '저장 중...' : '저장'}</button>
          {editing.mode === 'edit' && (
            <button type="button" disabled={busy} className={buttonStyles.danger} onClick={remove}>삭제</button>
          )}
          <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={onClose}>취소</button>
        </div>
      </form>
      {editing.mode === 'edit' && (
        <SwapActions schedule={editing.schedule} memberName={editing.row.name} busy={busy} run={run}
          onOpen={() => openSwap(storeId, editing.schedule.scheduleId)}
          onCancel={(swapId) => cancelSwap(storeId, swapId)}
          onRevert={(swapId) => revertSwap(storeId, swapId)} />
      )}
    </div>
  );
}

// 편집 팝오버의 대타 동작. 이 팝오버는 마감 안 된 날에만 열린다
function SwapActions({ schedule, memberName, busy, run, onOpen, onCancel, onRevert }: {
  schedule: Schedule;
  memberName: string;
  busy: boolean;
  run: (action: () => Promise<unknown>) => Promise<void>;
  onOpen: () => Promise<unknown>;
  onCancel: (swapId: number) => Promise<unknown>;
  onRevert: (swapId: number) => Promise<unknown>;
}) {
  const [confirm, confirmDialog] = useConfirm();
  const now = seoulNow();
  const swap = schedule.swap;
  const canOpen = canOpenSwap(schedule, now);
  const canRevert = canRevertSwap(schedule, now, false);
  if (!swap && !canOpen) return null;
  const shift = swapShiftLabel(schedule.startAt, schedule.endAt);

  const ask = async (options: Parameters<typeof confirm>[0], action: () => Promise<unknown>) => {
    if (await confirm(options)) await run(action);
  };

  return (
    <div data-testid="swap-actions" className="flex flex-col gap-2 border-t border-border pt-4">
      {confirmDialog}
      <h4 className="text-sm font-medium text-muted-foreground">대타</h4>
      {swap && <p className="text-sm font-medium">{swapChipLabel(swap)}</p>}
      <div className="flex flex-wrap gap-2">
        {canOpen && (
          <button type="button" disabled={busy} className={buttonStyles.secondary}
            onClick={() => void ask({
              title: `${memberName}님 대신 대타를 올릴까요?`,
              description: <ShiftDescription shift={shift} note="동료가 먼저 받으면 바로 그분 근무가 돼요." />,
              confirmLabel: '대타 올리기',
            }, onOpen)}>
            대타 올리기(대신)
          </button>
        )}
        {swap?.status === 'OPEN' && (
          <button type="button" disabled={busy} className={buttonStyles.danger}
            onClick={() => void ask({
              title: '대타 요청을 취소할까요?',
              description: <ShiftDescription shift={shift} note={`${swap.originalMemberName}님 근무로 그대로 남아요.`} />,
              confirmLabel: '요청 취소',
              danger: true,
            }, () => onCancel(swap.swapId))}>
            요청 취소
          </button>
        )}
        {swap && canRevert && (
          <button type="button" disabled={busy} className={buttonStyles.secondary}
            onClick={() => void ask({
              title: `${swap.originalMemberName}님 근무로 되돌릴까요?`,
              description: <ShiftDescription shift={shift} note={`${memberName}님에게서 빠지고 ${swap.originalMemberName}님 근무가 돼요.`} />,
              confirmLabel: '되돌리기',
            }, () => onRevert(swap.swapId))}>
            원래 담당자로 되돌리기
          </button>
        )}
      </div>
    </div>
  );
}

const SelectField = ({ id, label, value, onChange, options }: {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
  options: { value: string; label: string }[];
}) => (
  <div className="flex min-w-0 flex-col gap-1">
    <label htmlFor={id} className="text-sm font-medium text-muted-foreground">{label}</label>
    <select id={id} value={value} onChange={(e) => onChange(e.target.value)}
      className="rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm focus:border-violet-400/70 focus:outline-none">
      {options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
    </select>
  </div>
);

const TimeField = ({ id, label, value, onChange }: {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
}) => (
  <div className="flex flex-col gap-1">
    <label htmlFor={id} className="text-sm font-medium text-muted-foreground">{label}</label>
    <input id={id} type="time" step={60} required value={value} onChange={(e) => onChange(e.target.value)}
      className="rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm tabular-nums focus:border-violet-400/70 focus:outline-none" />
  </div>
);
