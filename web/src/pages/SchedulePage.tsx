import React, { useCallback, useEffect, useState } from 'react';
import { Navigate, useParams } from 'react-router';
import { ChevronLeft, ChevronRight, Copy, Lock, Plus } from 'lucide-react';
import { Popover } from 'radix-ui';
import { getClosedPeriodsBetween, type ClosedPeriod } from '@/api/closing';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import {
  copyPreviousWeek, createSchedule, deleteSchedule, getSchedules, updateSchedule, type Schedule,
} from '@/api/schedule';
import { getMembers } from '@/api/store';
import { StoreNav } from '@/components/store/store-nav';
import { AppShell, Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { ViewSizeToggle } from '@/components/ui/view-size-toggle';
import {
  addDays, breakLabel, businessDate, dayLabel, hoursLabel, isBreakBelowLegalMinimum, isWeeklyHolidayAllowanceEligible,
  legalMinimumBreakMinutes, requiredBreakForWork, scheduleLabel, seoulToday, shiftMinutes, shiftTimes, toShiftRange, totalWorkMinutes, weekDates, weekStartOf,
} from '@/lib/schedule';
import { isClosedDate } from '@/lib/closing';
import { canManageStore } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useMyStore } from '@/lib/useMyStore';
import { useViewSize, VIEW_SIZE_KEYS, type ViewSize } from '@/lib/viewSize';

// 주간 근무표 (MANAGER 이상)
export default function SchedulePage() {
  const storeId = Number(useParams().storeId);
  const { store, error } = useMyStore(storeId);

  if (error) {
    return <AppShell title="근무표"><FormError message={error.message} details={error.details} /></AppShell>;
  }
  if (store === undefined) {
    return <AppShell title="근무표"><p className="text-muted-foreground">불러오는 중...</p></AppShell>;
  }
  if (store === null || !canManageStore(store.role, store.status)) {
    return <Navigate to="/stores" replace state={{ alert: FORBIDDEN_MESSAGE }} />;
  }

  return (
    <AppShell title={store.name} description={<StoreNav store={store} current="schedules" />} wide>
      <WeeklyBoard storeId={storeId} />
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
  | { mode: 'new' }
  | { mode: 'create'; row: Row; date: string }
  | { mode: 'edit'; row: Row; schedule: Schedule };

interface Board {
  rows: Row[];
  schedules: Schedule[];
  /** 이 주와 겹치는 근태 마감. 마감된 날은 일정을 바꿀 수 없다 */
  closed: ClosedPeriod[];
}

/**
 * 보기 크기별 칸 높이와 글자 크기. 모바일(sm 미만)은 크기와 무관하게 "작게"(기존 크기)로 보인다.
 * cell: 칸 안의 모든 요소(칩, 추가 버튼, 빈 칸) 높이. 같게 맞춰야 근무 1건인 행과 빈 행의 높이가 같다
 */
// time: 칩 시간 글자. 칩 자체를 컨테이너로 삼아 좁을수록 줄인다(@max-*는 반응형 sm:보다 뒤에 생성되어 우선한다).
// 크기가 클수록 더 넓은 폭에서부터 줄여야 칸을 넘치지 않는다
const BOARD_SIZE: Record<ViewSize, { cell: string; time: string; sub: string }> = {
  small: {
    cell: 'h-8',
    time: 'text-xs @max-[5.5rem]:text-[0.65rem] @max-[4.5rem]:text-[0.55rem]',
    sub: 'text-[0.6rem]',
  },
  medium: {
    cell: 'h-8 sm:h-10',
    time: 'text-xs sm:text-sm @max-[6.5rem]:text-xs @max-[5.5rem]:text-[0.65rem] @max-[4.5rem]:text-[0.55rem]',
    sub: 'text-[0.6rem] sm:text-[0.7rem]',
  },
  large: {
    cell: 'h-8 sm:h-12',
    time: 'text-xs sm:text-base @max-[7.5rem]:text-sm @max-[6.5rem]:text-xs @max-[5.5rem]:text-[0.65rem] @max-[4.5rem]:text-[0.55rem]',
    sub: 'text-[0.6rem] sm:text-xs',
  },
};

// 가로 스크롤이 생겨도 직원 이름(왼쪽)과 주간 합계(오른쪽) 열은 고정
const STICKY_LEFT = 'sticky left-0 z-10 border-r border-border bg-background';
const STICKY_RIGHT = 'sticky right-0 z-10 border-l border-border bg-background';

const loadBoard = async (storeId: number, weekStart: string): Promise<Board> => {
  const weekEnd = addDays(weekStart, 6);
  const [members, schedules, closed] = await Promise.all([
    getMembers(storeId, 'ACTIVE'),
    getSchedules(storeId, weekStart, weekEnd),
    getClosedPeriodsBetween(storeId, weekStart, weekEnd),
  ]);
  const rows: Row[] = members.map((m) => ({ memberId: m.memberId, name: m.name, active: true }));
  for (const s of schedules) {
    if (!rows.some((r) => r.memberId === s.memberId)) {
      rows.push({ memberId: s.memberId, name: s.memberName, active: false });
    }
  }
  return { rows, schedules, closed };
};

function WeeklyBoard({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const today = seoulToday();
  const [weekStart, setWeekStart] = useState(() => weekStartOf(today));
  const [board, setBoard] = useState<Board | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editing, setEditing] = useState<Editing | null>(null);
  const [copying, setCopying] = useState(false);
  const [viewSize, setViewSize] = useViewSize(VIEW_SIZE_KEYS.scheduleBoard);

  useEffect(() => {
    let ignore = false;
    loadBoard(storeId, weekStart)
      .then((result) => !ignore && setBoard(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setBoard({ rows: [], schedules: [], closed: [] });
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, weekStart]);

  const reload = useCallback(async () => setBoard(await loadBoard(storeId, weekStart)), [storeId, weekStart]);

  const moveWeek = (start: string) => {
    setError(null);
    setNotice(null);
    setEditing(null);
    setBoard(null);
    setWeekStart(start);
  };

  const copy = async () => {
    if (!window.confirm('지난주 근무를 이번 주로 복사할까요? 이미 있는 근무와 겹치는 일정은 건너뜁니다.')) return;
    setError(null);
    setNotice(null);
    setCopying(true);
    try {
      const result = await copyPreviousWeek(storeId, weekStart);
      setNotice(`${result.createdCount}건 복사했어요.${result.skippedCount > 0 ? ` (겹치거나 퇴사한 직원의 일정 ${result.skippedCount}건 제외)` : ''}`);
      await reload();
    } catch (e) {
      setError(handleError(e));
    } finally {
      setCopying(false);
    }
  };

  const dates = weekDates(weekStart);
  const activeRows = board?.rows.filter((r) => r.active) ?? [];
  const isLocked = (date: string) => isClosedDate(date, board?.closed ?? []);
  const openDates = dates.filter((d) => !isLocked(d));
  // 대상 주에 마감된 날이 하루라도 있으면 서버가 복사 전체를 거절한다
  const weekHasLock = openDates.length < dates.length;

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
        onSaved={async () => { setEditing(null); await reload(); }} />
    </EditorPopover>
  );

  const toolbar = (
    <div className="flex flex-wrap items-center gap-2">
      <button type="button" aria-label="이전 주" className={buttonStyles.secondary} onClick={() => moveWeek(addDays(weekStart, -7))}>
        <ChevronLeft className="h-4 w-4" />
      </button>
      <span className="min-w-36 text-center text-sm font-medium tabular-nums">
        {dayLabel(weekStart)} ~ {dayLabel(addDays(weekStart, 6))}
      </span>
      <button type="button" aria-label="다음 주" className={buttonStyles.secondary} onClick={() => moveWeek(addDays(weekStart, 7))}>
        <ChevronRight className="h-4 w-4" />
      </button>
      <button type="button" className={buttonStyles.secondary} onClick={() => moveWeek(weekStartOf(today))}>이번 주</button>
      <button type="button" disabled={copying || board === null || weekHasLock}
        title={weekHasLock ? '근태가 마감된 날이 있는 주에는 복사할 수 없어요' : undefined}
        className={`${buttonStyles.secondary} flex items-center gap-1.5`} onClick={copy}>
        <Copy className="h-4 w-4" /> {copying ? '복사 중...' : '지난주 복사'}
      </button>
      {activeRows.length > 0 && openDates.length > 0 && editorFor({ mode: 'new' }, (
        <button type="button" className={`${buttonStyles.primarySmall} flex items-center gap-1.5`}>
          <Plus className="h-4 w-4" /> 근무 추가
        </button>
      ))}
      <ViewSizeToggle label="근무표 보기 크기" value={viewSize} onChange={setViewSize} />
    </div>
  );
  const size = BOARD_SIZE[viewSize];

  return (
    <Panel title="주간 근무표" action={toolbar}>
      <div className="flex flex-col gap-4">
        {notice && <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>}
        <FormError message={error?.message} details={error?.details} />
        {board === null && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {board?.rows.length === 0 && <p className="text-sm text-muted-foreground">근무 중인 직원이 없어요.</p>}
        {board && board.rows.length > 0 && (
          <div className="overflow-x-auto">
            {/* 모바일은 기존처럼 넓게 두고 가로 스크롤, 데스크톱은 1440px 화면(패널 약 1050px)에 스크롤 없이 들어가는 폭.
                그보다 좁은 창에서만 스크롤이 생기고, 이름·합계 열은 고정된다 */}
            <table className="w-full min-w-[64rem] table-fixed border-collapse text-sm sm:min-w-[50rem]">
              <thead>
                <tr>
                  <th className={`w-24 p-2 text-left font-medium text-muted-foreground ${STICKY_LEFT}`}>직원</th>
                  {dates.map((date) => (
                    <th key={date} className={`p-2 text-left font-medium ${date === today ? 'text-violet-600' : 'text-muted-foreground'}`}>
                      <span className="flex items-center gap-1">
                        {dayLabel(date)}
                        {isLocked(date) && <Lock data-testid="day-locked" aria-label="근태 마감됨" className="h-3.5 w-3.5" />}
                      </span>
                    </th>
                  ))}
                  <th className={`w-24 p-2 text-left font-medium text-muted-foreground ${STICKY_RIGHT}`}
                    title="휴게시간을 뺀 실근무 시간. 주 15시간 이상이면 주휴수당 대상">
                    주간 합계
                  </th>
                </tr>
              </thead>
              <tbody>
                {board.rows.map((row) => {
                  const rowSchedules = board.schedules.filter((s) => s.memberId === row.memberId);
                  const weekly = totalWorkMinutes(rowSchedules);
                  return (
                    <tr key={row.memberId} data-testid="schedule-row" className="border-t border-border align-top">
                      <td className={`p-2 align-middle font-medium ${STICKY_LEFT}`}>
                        <span className="flex items-center gap-1.5 truncate">
                          <span className="truncate">{row.name}</span>
                          {!row.active && <span className="shrink-0 text-xs font-normal text-muted-foreground">퇴사</span>}
                        </span>
                      </td>
                      {dates.map((date) => {
                        const daySchedules = rowSchedules.filter((s) => businessDate(s.startAt) === date);
                        const addLabel = `${row.name} ${dayLabel(date)} 근무 추가`;
                        const locked = isLocked(date);
                        const canAdd = row.active && !locked;
                        return (
                          <td key={date} className={`p-1.5 ${locked ? 'bg-foreground/[0.03]' : ''}`}>
                            {/* 칸 안의 모든 요소는 같은 높이(size.cell)로 맞춰, 근무 1건인 행과 빈 행의 높이가 같다 */}
                            <div className="group/cell relative flex flex-col gap-1">
                              {daySchedules.length === 0 && canAdd && editorFor({ mode: 'create', row, date }, (
                                <button type="button" aria-label={addLabel}
                                  className={`group/add flex ${size.cell} w-full items-center justify-center gap-1 rounded-xl border border-dashed border-transparent ${size.time} font-medium text-muted-foreground/40 transition-colors hover:border-violet-400/70 hover:bg-violet-500/5 hover:text-violet-600 focus-visible:border-violet-400/70 focus-visible:text-violet-600 data-[state=open]:border-violet-400/70 data-[state=open]:text-violet-600`}>
                                  <Plus className="h-3.5 w-3.5" />
                                  <span className="hidden group-hover/add:inline group-focus-visible/add:inline group-data-[state=open]/add:inline">추가</span>
                                </button>
                              ))}
                              {daySchedules.length === 0 && !canAdd && <div className={size.cell} />}
                              {daySchedules.map((s) => {
                                const { start, end } = shiftTimes(s.startAt, s.endAt);
                                const overnight = businessDate(s.endAt) !== date;
                                const rest = breakLabel(s.breakMinutes);
                                if (locked) {
                                  // 마감된 날: 같은 모양이지만 누를 수 없다
                                  return (
                                    <button key={s.scheduleId} type="button" disabled title={`${scheduleLabel(s)} · 근태 마감됨`}
                                      aria-label={`${row.name} ${dayLabel(date)} ${scheduleLabel(s)} 근태 마감됨`}
                                      className={`flex ${size.cell} w-full items-center gap-1 overflow-hidden rounded-xl bg-foreground/5 px-1.5 text-left ${size.time} font-medium tabular-nums text-muted-foreground`}>
                                      <Lock className="h-3 w-3 shrink-0" />
                                      <span className="truncate">
                                        {start}–{end}{overnight && <sup className={`ml-0.5 ${size.sub}`}>+1</sup>}
                                      </span>
                                    </button>
                                  );
                                }
                                return (
                                  <div key={s.scheduleId}>
                                    {editorFor({ mode: 'edit', row, schedule: s }, (
                                      // 칩이 칸 너비를 다 쓰고, 칩 자체를 컨테이너로 삼아 좁을수록 시간 글자를 줄인다.
                                      // 시작~종료는 줄바꿈·말줄임 없이 항상 다 보인다
                                      <button type="button" title={scheduleLabel(s)}
                                        aria-label={`${row.name} ${dayLabel(date)} ${scheduleLabel(s)} 수정`}
                                        className={`@container flex ${size.cell} w-full flex-col justify-center overflow-hidden rounded-xl bg-violet-500/10 px-1.5 text-left font-medium leading-tight tabular-nums text-violet-700 hover:bg-violet-500/20 data-[state=open]:ring-2 data-[state=open]:ring-violet-400 dark:text-violet-300`}>
                                        {/* overflow-hidden: 글자가 칸을 넘쳐 표 전체에 가로 스크롤이 생기지 않게 한다 */}
                                        <span className={`whitespace-nowrap ${size.time}`}>
                                          {start}–{end}
                                          {overnight && <sup className={`ml-0.5 ${size.sub} text-violet-500`}>+1</sup>}
                                        </span>
                                        {/* 휴게시간은 칩 안 둘째 줄. 칩 높이(size.cell)는 그대로라 행 높이가 변하지 않는다 */}
                                        {rest && <span className={`truncate ${size.sub} font-normal text-violet-500`}>{rest}</span>}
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
                        {/* 주휴 배지는 합계 시간 아래 줄 */}
                        <div className="flex flex-col items-start gap-1 whitespace-nowrap">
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
        )}
      </div>
    </Panel>
  );
}

const editingKey = (editing: Editing) => {
  if (editing.mode === 'new') return 'new';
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
          className="z-50 w-80 max-w-[calc(100vw-2rem)] rounded-3xl border border-border bg-popover p-5 text-popover-foreground shadow-xl">
          {children}
        </Popover.Content>
      </Popover.Portal>
    </Popover.Root>
  );
}

function ScheduleEditor({ storeId, editing, rows, dates, defaultDate, onClose, onSaved }: {
  storeId: number;
  editing: Editing;
  /** 상단 "근무 추가"에서 고를 수 있는 직원(ACTIVE)과 이번 주 날짜 */
  rows: Row[];
  dates: string[];
  defaultDate: string;
  onClose: () => void;
  onSaved: () => Promise<void>;
}) {
  const handleError = useApiErrorHandler();
  const initial = editing.mode === 'edit'
    ? shiftTimes(editing.schedule.startAt, editing.schedule.endAt)
    : { start: '09:00', end: '18:00' };
  const [memberId, setMemberId] = useState(() => {
    if (editing.mode === 'new') return rows[0]?.memberId ?? 0;
    return editing.row.memberId;
  });
  const [date, setDate] = useState(() => {
    if (editing.mode === 'new') return defaultDate;
    return editing.mode === 'edit' ? businessDate(editing.schedule.startAt) : editing.date;
  });
  const [start, setStart] = useState(initial.start);
  const [end, setEnd] = useState(initial.end);
  // null이면 근무 길이에 따른 법정 최소 휴게시간을 따라간다. 직접 입력하거나 기존 근무를 수정할 때는 그 값을 유지
  const [manualBreak, setManualBreak] = useState<number | null>(
    editing.mode === 'edit' ? editing.schedule.breakMinutes : null,
  );
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const overnight = end <= start;
  const range = toShiftRange(date, start, end);
  const length = shiftMinutes(range.startAt, range.endAt);
  const legalMinimum = legalMinimumBreakMinutes(length);
  const breakMinutes = manualBreak ?? legalMinimum;
  // 실근무(근무 길이 - 휴게) 기준으로 판정. 예: 09:00~17:00에 휴게 30분이면 실근무 7.5시간이라 적법
  const belowLegal = isBreakBelowLegalMinimum(length, breakMinutes);

  const run = async (action: () => Promise<unknown>) => {
    setError(null);
    setBusy(true);
    try {
      await action();
      await onSaved();
    } catch (e) {
      setError(handleError(e));
      setBusy(false);
    }
  };

  const save = () => {
    const input = { ...range, breakMinutes };
    return run(() => editing.mode === 'edit'
      ? updateSchedule(storeId, editing.schedule.scheduleId, input)
      : createSchedule(storeId, memberId, input));
  };

  const remove = () => {
    if (editing.mode !== 'edit' || !window.confirm('이 근무를 삭제할까요?')) return;
    return run(() => deleteSchedule(storeId, editing.schedule.scheduleId));
  };

  return (
    <div className="flex flex-col gap-4">
      <h3 className="font-semibold">
        {editing.mode === 'new'
          ? '근무 추가'
          : `${editing.row.name} · ${dayLabel(date)} ${editing.mode === 'edit' ? '근무 수정' : '근무 추가'}`}
      </h3>
      {editing.mode === 'new' && (
        <div className="grid grid-cols-2 gap-3">
          <SelectField id="shift-member" label="직원" value={String(memberId)} onChange={(v) => setMemberId(Number(v))}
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
            <input id="shift-break" type="number" min={0} step={5} required value={breakMinutes}
              onChange={(e) => setManualBreak(e.target.value === '' ? 0 : Math.max(0, Math.floor(Number(e.target.value))))}
              className="w-24 rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm tabular-nums focus:border-violet-400/70 focus:outline-none" />
            <span data-testid="work-time" className="text-sm text-muted-foreground">
              실근무 <span className="font-medium text-foreground">{hoursLabel(Math.max(0, length - breakMinutes))}</span>
            </span>
          </div>
        </div>
        {belowLegal && (
          <p role="alert" className="rounded-2xl bg-amber-500/10 px-3 py-2 text-sm text-amber-700 dark:text-amber-400">
            실근무 {hoursLabel(length - breakMinutes)}에는 휴게 {hoursLabel(requiredBreakForWork(length - breakMinutes))} 이상이 필요해요
            (근로기준법 제54조: 실근무 4시간 이상 30분, 8시간 이상 1시간). 저장은 할 수 있어요.
            <button type="button" className="ml-1 font-medium underline" onClick={() => setManualBreak(legalMinimum)}>
              {hoursLabel(legalMinimum)}로 맞추기
            </button>
          </p>
        )}
        <FormError message={error?.message} details={error?.details} />
        <div className="flex flex-wrap gap-2">
          <button type="submit" disabled={busy} className={buttonStyles.primarySmall}>{busy ? '저장 중...' : '저장'}</button>
          {editing.mode === 'edit' && (
            <button type="button" disabled={busy} className={buttonStyles.danger} onClick={remove}>삭제</button>
          )}
          <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={onClose}>취소</button>
        </div>
      </form>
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
