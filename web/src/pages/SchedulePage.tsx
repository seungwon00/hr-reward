import React, { useCallback, useEffect, useState } from 'react';
import { Navigate, useParams } from 'react-router';
import { ChevronLeft, ChevronRight, Copy, Plus } from 'lucide-react';
import { Popover } from 'radix-ui';
import { FORBIDDEN_MESSAGE, type ErrorView } from '@/api/errorMessage';
import {
  copyPreviousWeek, createSchedule, deleteSchedule, getSchedules, updateSchedule, type Schedule,
} from '@/api/schedule';
import { getMembers } from '@/api/store';
import { StoreNav } from '@/components/store/store-nav';
import { AppShell, Panel } from '@/components/ui/app-shell';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import {
  addDays, businessDate, dayLabel, hoursLabel, isWeeklyHolidayAllowanceEligible, seoulToday, shiftLabel, shiftTimes,
  toShiftRange, totalMinutes, weekDates, weekStartOf,
} from '@/lib/schedule';
import { canManageStore } from '@/lib/storeRole';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useMyStore } from '@/lib/useMyStore';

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

type Editing =
  | { mode: 'create'; row: Row; date: string }
  | { mode: 'edit'; row: Row; schedule: Schedule };

interface Board {
  rows: Row[];
  schedules: Schedule[];
}

const loadBoard = async (storeId: number, weekStart: string): Promise<Board> => {
  const [members, schedules] = await Promise.all([
    getMembers(storeId, 'ACTIVE'),
    getSchedules(storeId, weekStart, addDays(weekStart, 6)),
  ]);
  const rows: Row[] = members.map((m) => ({ memberId: m.memberId, name: m.name, active: true }));
  for (const s of schedules) {
    if (!rows.some((r) => r.memberId === s.memberId)) {
      rows.push({ memberId: s.memberId, name: s.memberName, active: false });
    }
  }
  return { rows, schedules };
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

  useEffect(() => {
    let ignore = false;
    loadBoard(storeId, weekStart)
      .then((result) => !ignore && setBoard(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setBoard({ rows: [], schedules: [] });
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
      <button type="button" disabled={copying || board === null} className={`${buttonStyles.secondary} flex items-center gap-1.5`} onClick={copy}>
        <Copy className="h-4 w-4" /> {copying ? '복사 중...' : '지난주 복사'}
      </button>
    </div>
  );

  // 칸마다 팝오버를 두고, 열린 것은 editing 하나뿐이다
  const editorFor = (target: Editing, trigger: React.ReactElement) => (
    <EditorPopover open={editing !== null && editingKey(editing) === editingKey(target)}
      onOpenChange={(open) => {
        setError(null);
        setEditing(open ? target : null);
      }}
      trigger={trigger}>
      <ScheduleEditor storeId={storeId} editing={target}
        onClose={() => setEditing(null)}
        onSaved={async () => { setEditing(null); await reload(); }} />
    </EditorPopover>
  );

  return (
    <Panel title="주간 근무표" action={toolbar}>
      <div className="flex flex-col gap-4">
        {notice && <p role="status" className="rounded-2xl bg-violet-500/10 px-4 py-3 text-sm text-violet-600">{notice}</p>}
        <FormError message={error?.message} details={error?.details} />
        {board === null && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {board?.rows.length === 0 && <p className="text-sm text-muted-foreground">근무 중인 직원이 없어요.</p>}
        {board && board.rows.length > 0 && (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[60rem] table-fixed border-collapse text-sm">
              <thead>
                <tr>
                  <th className="w-28 p-2 text-left font-medium text-muted-foreground">직원</th>
                  {dates.map((date) => (
                    <th key={date} className={`p-2 text-left font-medium ${date === today ? 'text-violet-600' : 'text-muted-foreground'}`}>
                      {dayLabel(date)}
                    </th>
                  ))}
                  <th className="w-28 p-2 text-left font-medium text-muted-foreground"
                    title="휴게시간을 포함한 예정 근무 기준. 주 15시간 이상이면 주휴수당 대상">
                    주간 합계
                  </th>
                </tr>
              </thead>
              <tbody>
                {board.rows.map((row) => {
                  const rowSchedules = board.schedules.filter((s) => s.memberId === row.memberId);
                  const weekly = totalMinutes(rowSchedules);
                  return (
                    <tr key={row.memberId} data-testid="schedule-row" className="border-t border-border align-top">
                      <td className="p-2 font-medium">
                        {row.name}
                        {!row.active && <span className="block text-xs font-normal text-muted-foreground">퇴사</span>}
                      </td>
                      {dates.map((date) => (
                        <td key={date} className="group p-1.5">
                          <div className="flex flex-col gap-1">
                            {rowSchedules
                              .filter((s) => businessDate(s.startAt) === date)
                              .map((s) => (
                                <div key={s.scheduleId}>
                                  {editorFor({ mode: 'edit', row, schedule: s }, (
                                    <button type="button"
                                      className="w-full rounded-xl bg-violet-500/10 px-2 py-1.5 text-left text-xs font-medium tabular-nums text-violet-700 hover:bg-violet-500/20 data-[state=open]:ring-2 data-[state=open]:ring-violet-400 dark:text-violet-300">
                                      {shiftLabel(s.startAt, s.endAt)}
                                    </button>
                                  ))}
                                </div>
                              ))}
                            {/* 자리는 항상 차지하고 보이기만 바꿔서 마우스를 올려도 행 높이가 변하지 않는다.
                                마우스가 없는 기기(hover: none)에서는 항상 보인다 */}
                            {row.active && editorFor({ mode: 'create', row, date }, (
                              <button type="button" aria-label={`${row.name} ${dayLabel(date)} 근무 추가`}
                                className="flex h-7 items-center justify-center rounded-xl border border-dashed border-border text-muted-foreground opacity-0 transition-opacity hover:border-violet-400/70 hover:text-violet-600 group-hover:opacity-100 focus-visible:opacity-100 data-[state=open]:opacity-100 [@media(hover:none)]:opacity-100">
                                <Plus className="h-3.5 w-3.5" />
                              </button>
                            ))}
                          </div>
                        </td>
                      ))}
                      <td className="p-2">
                        <div className="flex flex-col items-start gap-1">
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

const editingKey = (editing: Editing) =>
  editing.mode === 'edit' ? `e${editing.schedule.scheduleId}` : `c${editing.row.memberId}-${editing.date}`;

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

function ScheduleEditor({ storeId, editing, onClose, onSaved }: {
  storeId: number;
  editing: Editing;
  onClose: () => void;
  onSaved: () => Promise<void>;
}) {
  const handleError = useApiErrorHandler();
  const initial = editing.mode === 'edit'
    ? shiftTimes(editing.schedule.startAt, editing.schedule.endAt)
    : { start: '09:00', end: '18:00' };
  const date = editing.mode === 'edit' ? businessDate(editing.schedule.startAt) : editing.date;
  const [start, setStart] = useState(initial.start);
  const [end, setEnd] = useState(initial.end);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const overnight = end <= start;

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
    const { startAt, endAt } = toShiftRange(date, start, end);
    return run(() => editing.mode === 'edit'
      ? updateSchedule(storeId, editing.schedule.scheduleId, startAt, endAt)
      : createSchedule(storeId, editing.row.memberId, startAt, endAt));
  };

  const remove = () => {
    if (editing.mode !== 'edit' || !window.confirm('이 근무를 삭제할까요?')) return;
    return run(() => deleteSchedule(storeId, editing.schedule.scheduleId));
  };

  return (
    <div className="flex flex-col gap-4">
      <h3 className="font-semibold">
        {editing.row.name} · {dayLabel(date)} {editing.mode === 'edit' ? '근무 수정' : '근무 추가'}
      </h3>
      <form className="flex flex-col gap-4" onSubmit={(e) => { e.preventDefault(); void save(); }}>
        <div className="flex flex-wrap items-end gap-3">
          <TimeField id="shift-start" label="시작" value={start} onChange={setStart} />
          <span className="pb-3 text-muted-foreground">~</span>
          <TimeField id="shift-end" label={overnight ? '종료 (익일)' : '종료'} value={end} onChange={setEnd} />
        </div>
        {overnight && <p className="text-sm text-muted-foreground">종료 시각이 시작보다 이르면 다음 날 종료되는 야간 근무로 저장돼요.</p>}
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
