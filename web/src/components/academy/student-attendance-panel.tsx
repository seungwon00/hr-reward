import React, { useEffect, useState } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import {
  addStudentVisit, correctStudentVisit, getStudentMonth, markSession, unmarkSession, voidStudentVisit,
  type CalendarSession, type StudentMonth, type StudentVisit,
} from '@/api/studentAttendance';
import { AttendanceChip } from '@/components/academy/attendance-chip';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { hhmm, WEEKDAYS } from '@/lib/academy';
import { dayLabel } from '@/lib/schedule';
import { clockOf, monthGrid, SESSION_STATUS_TONE, shiftMonth, TONE_CLASS } from '@/lib/studentAttendance';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { usePrompt } from '@/lib/usePrompt';

/**
 * 학생 한 명의 출석 달력 (원장·실장). 날짜를 고르면 그날 수업 판정과 방문 기록이 나오고,
 * 방문 추가·시각 수정·무효, 사유 결석·출석 인정을 할 수 있다. 수정은 판정용 시각만 바꾸고 원본은 남는다
 */
export function StudentAttendancePanel({ storeId, studentId, today }: {
  storeId: number;
  studentId: number;
  today: string;
}) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [prompt, promptDialog] = usePrompt();
  const [month, setMonth] = useState(today.slice(0, 7));
  const [data, setData] = useState<StudentMonth | null>(null);
  const [selected, setSelected] = useState(today);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    getStudentMonth(storeId, studentId, month)
      .then((result) => !ignore && setData(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, studentId, month, version]);

  // 성공하면 true (입력 칸을 닫거나 비운다)
  const run = async (action: () => Promise<unknown>): Promise<boolean> => {
    setBusy(true);
    setError(null);
    try {
      await action();
      setVersion((v) => v + 1);
      return true;
    } catch (e) {
      setError(handleError(e));
      return false;
    } finally {
      setBusy(false);
    }
  };

  const goMonth = (delta: number) => {
    const next = shiftMonth(month, delta);
    setMonth(next);
    setSelected(next === today.slice(0, 7) ? today : `${next}-01`);
  };

  const excuse = async (s: CalendarSession) => {
    const memo = await prompt({
      title: `${dayLabel(s.date)} ${s.className} 사유 결석`, description: '결석·지각·조퇴로 보지 않아요.',
      label: '사유 (선택, 예: 병결)', maxLength: 100, confirmLabel: '사유 결석으로 표시',
    });
    if (memo === null) return;
    void run(() => markSession(storeId, { studentId, scheduleId: s.scheduleId, date: s.date, type: 'EXCUSED', memo }));
  };

  const voidVisit = async (v: StudentVisit) => {
    if (!(await confirm({
      title: '이 방문 기록을 무효로 할까요?', description: '잘못 누른 PIN 등. 출석 판정에서 빠지고, 기록은 무효로 남아요.',
      confirmLabel: '무효 처리', danger: true,
    }))) return;
    void run(() => voidStudentVisit(storeId, v.visitId));
  };

  const daySessions = data?.sessions.filter((s) => s.date === selected) ?? [];
  const dayVisits = data?.visits?.filter((v) => v.effectiveCheckInAt.slice(0, 10) === selected) ?? [];
  const dayHolidays = data?.holidays.filter((h) => h.date === selected) ?? [];

  return (
    <Section title="출석 달력" action={
      <span className="flex items-center gap-1">
        <button type="button" aria-label="이전 달" className={buttonStyles.secondary} onClick={() => goMonth(-1)}>
          <ChevronLeft className="h-4 w-4" />
        </button>
        <span className="w-20 text-center text-sm font-medium tabular-nums">{month.replace('-', '. ')}</span>
        <button type="button" aria-label="다음 달" className={buttonStyles.secondary} onClick={() => goMonth(1)}>
          <ChevronRight className="h-4 w-4" />
        </button>
      </span>
    }>
      {confirmDialog}
      {promptDialog}
      <div className="flex flex-col gap-5">
        <FormError message={error?.message} details={error?.details} />
        {data === null && !error && <LoadingBlock lines={4} />}
        {data && <MonthGrid data={data} month={month} today={today} selected={selected} onSelect={setSelected} />}

        <section className="flex flex-col gap-3" data-testid="attendance-day">
          <h3 className="text-sm font-semibold">{dayLabel(selected)}</h3>
          {dayHolidays.map((h) => (
            <p key={`${h.date}-${h.classId}`} className="text-sm text-muted-foreground">
              {h.className ? `${h.className} 휴강` : '휴원'}{h.reason && ` · ${h.reason}`}
            </p>
          ))}
          {daySessions.length === 0 && dayHolidays.length === 0 && <p className="text-sm text-muted-foreground">이날은 수업이 없어요.</p>}
          <ul className="flex flex-col gap-2">
            {daySessions.map((s) => (
              <li key={s.scheduleId} data-testid="session-row"
                className="flex flex-col gap-2 rounded-2xl border border-border px-3 py-2 text-sm sm:flex-row sm:flex-wrap sm:items-center">
                <span className="flex flex-wrap items-center gap-2">
                  <span className="font-medium">{s.className}</span>
                  <span className="tabular-nums text-muted-foreground">{hhmm(s.startTime)}–{hhmm(s.endTime)}</span>
                  <AttendanceChip attendance={s.attendance} />
                  {s.attendance.markMemo && <span className="text-xs text-muted-foreground">{s.attendance.markMemo}</span>}
                </span>
                <span className="flex flex-wrap gap-1.5 sm:ml-auto">
                  {s.attendance.markType !== 'EXCUSED' && (
                    <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void excuse(s)}>사유 결석</button>
                  )}
                  {s.attendance.markType !== 'PRESENT_OVERRIDE' && s.date <= today && (
                    <button type="button" disabled={busy} className={buttonStyles.secondary}
                      onClick={() => void run(() => markSession(storeId, {
                        studentId, scheduleId: s.scheduleId, date: s.date, type: 'PRESENT_OVERRIDE',
                      }))}>출석 인정</button>
                  )}
                  {s.attendance.markId !== null && (
                    <button type="button" disabled={busy} className={buttonStyles.secondary}
                      onClick={() => void run(() => unmarkSession(storeId, s.attendance.markId as number))}>표시 지우기</button>
                  )}
                </span>
              </li>
            ))}
          </ul>

          {data?.visits && (
            <>
              <h4 className="text-xs font-semibold text-muted-foreground">방문 기록</h4>
              {dayVisits.length === 0 && <p className="text-sm text-muted-foreground">이날 태블릿 기록이 없어요.</p>}
              <ul className="flex flex-col gap-2">
                {dayVisits.map((v) => (
                  <VisitRow key={v.visitId} visit={v} busy={busy} onVoid={() => void voidVisit(v)}
                    onCorrect={(checkInAt, checkOutAt) => run(() => correctStudentVisit(storeId, v.visitId, { checkInAt, checkOutAt }))} />
                ))}
              </ul>
              {selected <= today && (
                <AddVisitForm date={selected} busy={busy}
                  onAdd={(checkInAt, checkOutAt) => run(() => addStudentVisit(storeId, { studentId, checkInAt, checkOutAt }))} />
              )}
            </>
          )}
        </section>
      </div>
    </Section>
  );
}

function MonthGrid({ data, month, today, selected, onSelect }: {
  data: StudentMonth;
  month: string;
  today: string;
  selected: string;
  onSelect: (date: string) => void;
}) {
  return (
    <div className="grid grid-cols-7 gap-1 text-center text-xs" data-testid="month-grid">
      {WEEKDAYS.map((d) => <span key={d} className="py-1 text-muted-foreground">{d}</span>)}
      {monthGrid(month).flat().map((date, i) => {
        if (date === null) return <span key={`pad-${i}`} />;
        const sessions = data.sessions.filter((s) => s.date === date);
        const holiday = data.holidays.some((h) => h.date === date && h.classId === null);
        return (
          <button key={date} type="button" onClick={() => onSelect(date)} aria-pressed={date === selected}
            aria-label={`${dayLabel(date)} 수업 ${sessions.length}개`}
            className={`flex min-h-12 flex-col items-center gap-1 rounded-xl p-1 ${date === selected ? 'bg-violet-600/10 ring-1 ring-violet-600' : 'hover:bg-foreground/5'}`}>
            <span className={`tabular-nums ${date === today ? 'font-bold text-violet-600' : ''} ${holiday ? 'text-destructive' : ''}`}>
              {Number(date.slice(8))}
            </span>
            <span className="flex flex-wrap justify-center gap-0.5">
              {sessions.map((s) => (
                <span key={s.scheduleId} className={`h-1.5 w-1.5 rounded-full ${TONE_CLASS[SESSION_STATUS_TONE[s.attendance.status]]} ring-1 ring-current`} />
              ))}
            </span>
          </button>
        );
      })}
    </div>
  );
}

function VisitRow({ visit, busy, onVoid, onCorrect }: {
  visit: StudentVisit;
  busy: boolean;
  onVoid: () => void;
  onCorrect: (checkInAt: string, checkOutAt: string | null) => Promise<boolean>;
}) {
  const [editing, setEditing] = useState(false);
  const [inTime, setInTime] = useState(clockOf(visit.effectiveCheckInAt));
  const [outTime, setOutTime] = useState(clockOf(visit.effectiveCheckOutAt));
  const date = visit.effectiveCheckInAt.slice(0, 10);
  const id = `visit-${visit.visitId}`;

  return (
    <li className={`flex flex-col gap-2 rounded-2xl bg-foreground/[0.03] px-3 py-2 text-sm sm:flex-row sm:flex-wrap sm:items-center ${visit.voided ? 'opacity-60' : ''}`}
      data-testid="visit-row">
      <span className="flex flex-col gap-0.5 sm:flex-row sm:flex-wrap sm:items-center sm:gap-2">
      <span className="tabular-nums">
        등원 {clockOf(visit.effectiveCheckInAt)}
        {' · '}하원 {visit.effectiveCheckOutAt ? clockOf(visit.effectiveCheckOutAt) : visit.open ? '아직' : '기록 없음'}
      </span>
      <span className="text-xs text-muted-foreground">
        {visit.source === 'KIOSK' ? '태블릿' : '직접 추가'}
        {visit.corrected && ` · 수정됨 (원래 ${clockOf(visit.checkInAt)}–${clockOf(visit.checkOutAt) || '?'})`}
        {visit.voided && ' · 무효'}
      </span>
      </span>
      {!visit.voided && (
        <span className="flex gap-1.5 sm:ml-auto">
          {!visit.open && (
            <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => setEditing((e) => !e)}>시각 수정</button>
          )}
          <button type="button" disabled={busy} className={buttonStyles.danger} onClick={onVoid}>무효</button>
        </span>
      )}
      {editing && (
        <form className="flex w-full flex-wrap items-end gap-2" onSubmit={(e) => {
          e.preventDefault();
          void onCorrect(`${date}T${inTime}:00`, outTime ? `${date}T${outTime}:00` : null).then((ok) => ok && setEditing(false));
        }}>
          <TimeField id={`${id}-in`} label="등원" value={inTime} onChange={setInTime} required />
          <TimeField id={`${id}-out`} label="하원" value={outTime} onChange={setOutTime} required={!visit.missedCheckOut} />
          <button type="submit" disabled={busy || inTime === ''} className={buttonStyles.primarySmall}>저장</button>
        </form>
      )}
    </li>
  );
}

function AddVisitForm({ date, busy, onAdd }: {
  date: string;
  busy: boolean;
  onAdd: (checkInAt: string, checkOutAt: string) => Promise<boolean>;
}) {
  const [inTime, setInTime] = useState('');
  const [outTime, setOutTime] = useState('');
  const submit = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void onAdd(`${date}T${inTime}:00`, `${date}T${outTime}:00`).then((ok) => {
      if (!ok) return;
      setInTime('');
      setOutTime('');
    });
  };
  return (
    <form className="flex flex-wrap items-end gap-2 rounded-2xl border border-dashed border-border p-3" onSubmit={submit}>
      <p className="w-full text-xs text-muted-foreground">태블릿을 못 쓴 날은 방문을 직접 추가하세요.</p>
      <TimeField id="add-visit-in" label="등원" value={inTime} onChange={setInTime} required />
      <TimeField id="add-visit-out" label="하원" value={outTime} onChange={setOutTime} required />
      <button type="submit" disabled={busy || inTime === '' || outTime === ''} className={buttonStyles.secondary}>방문 추가</button>
    </form>
  );
}

function TimeField({ id, label, value, onChange, required }: {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
  required: boolean;
}) {
  return (
    <div className="flex flex-col gap-1 text-xs font-medium text-muted-foreground">
      <label htmlFor={id}>{label}</label>
      <input id={id} type="time" value={value} onChange={(e) => onChange(e.target.value)} required={required}
        className={`${INPUT} text-foreground`} />
    </div>
  );
}
