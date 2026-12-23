import { type ReactNode, useCallback, useEffect, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import { getTodayBoard, type TodayBoard } from '@/api/studentAttendance';
import { AttendanceChip } from '@/components/academy/attendance-chip';
import { EmptyTimetable } from '@/components/illustrations/empty-timetable';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { gradeLabel, hhmm } from '@/lib/academy';
import { dayLabel } from '@/lib/schedule';
import { boardGroups, boardSummary, filterBoardByGroup, presenceLabel, sessionSummary } from '@/lib/studentAttendance';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const REFRESH_MS = 30_000;

/**
 * 오늘 출석 보드: 수업(반·시간)마다 학생별 지금 상태(학원에 있음·하원함·아직 안 옴)와 그 수업 판정 배지.
 * 위 숫자: 등원(오늘 방문 있음) / 아직 안 옴 / 미등원(수업 시작 후 미연결) / 지각. 강사는 담당 반만 온다 (서버).
 * 학생마다 소속 반 이름을 보여 주고, 소속 반으로 거를 수 있다 (거르면 숫자도 그 반 기준).
 * 태블릿 입력이 바로 보이게 30초마다 다시 불러온다
 */
export function TodayBoardPanel({ storeId, emptyAction }: { storeId: number; emptyAction?: ReactNode }) {
  const handleError = useApiErrorHandler();
  const [board, setBoard] = useState<TodayBoard | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    getTodayBoard(storeId)
      .then((result) => {
        if (ignore) return;
        setBoard(result);
        setError(null);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    const timer = setTimeout(() => setVersion((v) => v + 1), REFRESH_MS);
    return () => {
      ignore = true;
      clearTimeout(timer);
    };
  }, [handleError, storeId, version]);

  const refresh = useCallback(() => setVersion((v) => v + 1), []);

  return (
    <Section title={board ? `오늘 수업 · ${dayLabel(board.date)}` : '오늘 수업'}
      action={<button type="button" className={buttonStyles.secondary} onClick={refresh} aria-label="새로고침">
        <RefreshCw className="h-4 w-4" />
      </button>}>
      <FormError message={error?.message} details={error?.details} />
      {board === null && !error && <LoadingBlock />}
      {board && <TodayBoardView board={board} emptyAction={emptyAction} />}
    </Section>
  );
}

export function TodayBoardView({ board, emptyAction }: { board: TodayBoard; emptyAction?: ReactNode }) {
  const [groupId, setGroupId] = useState<number | null>(null);
  if (board.sessions.length === 0) {
    return (
      <EmptyState illustration={EmptyTimetable} title="오늘은 수업이 없어요."
        description={`${ACADEMY_WORDS.lessonsMenu}에서 수업 요일과 시간을 정하면 여기에 학생 출석이 나와요.`} action={emptyAction} />
    );
  }
  const groups = boardGroups(board.sessions);
  // 보드를 다시 불러와 고른 소속 반이 사라졌으면 전체로
  const selected = groups.some((g) => g.groupId === groupId) ? groupId : null;
  const sessions = filterBoardByGroup(board.sessions, selected);
  const total = boardSummary(sessions);
  return (
    <div className="flex flex-col gap-4">
      {groups.length > 0 && (
        <div className="flex items-center gap-2 text-sm">
          <label htmlFor="board-group-filter" className="text-muted-foreground">소속 반</label>
          <select id="board-group-filter" value={selected ?? ''}
            onChange={(e) => setGroupId(e.target.value === '' ? null : Number(e.target.value))}
            className="rounded-xl border border-border bg-background px-3 py-1.5 text-sm">
            <option value="">전체</option>
            {groups.map((g) => <option key={g.groupId} value={g.groupId}>{g.name}</option>)}
          </select>
        </div>
      )}
      {/* 기준이 다른 두 묶음: 학원에 온 학생(태블릿 방문) / 수업 결과. 수업이 끝난 뒤 온 학생은 등원 1 + 결석 1 */}
      <div className="grid gap-4 lg:grid-cols-[minmax(0,2fr)_minmax(0,4fr)]" data-testid="board-stats">
        <div className="flex flex-col gap-1.5">
          <p className="text-xs font-medium text-muted-foreground">학원에 온 학생 · 태블릿 등원 기준</p>
          <StatRow label="학원에 온 학생" columns={2}>
            <Stat label="등원" value={total.arrived} unit="명" tone="accent" />
            <Stat label="오늘 안 옴" value={total.notYet} unit="명" />
          </StatRow>
        </div>
        <div className="flex flex-col gap-1.5">
          <p className="text-xs font-medium text-muted-foreground">수업 결과 · 시작한 수업 기준</p>
          <StatRow label="수업 결과">
            <Stat label="출석" value={total.present} unit="명" />
            <Stat label="지각" value={total.late} unit="명" />
            <Stat label="결석" value={total.absent} unit="명" />
            <Stat label="아직 안 옴" value={total.notArrived} unit="명" />
          </StatRow>
        </div>
      </div>
      {sessions.map((session) => {
        const summary = sessionSummary(session);
        return (
          <section key={session.scheduleId} className="rounded-2xl border border-border p-4" data-testid="board-session">
            <header className="mb-3 flex flex-wrap items-baseline gap-x-3 gap-y-1">
              <h3 className="font-semibold">{session.className}</h3>
              <span className="text-sm tabular-nums text-muted-foreground">
                {hhmm(session.startTime)}–{hhmm(session.endTime)}{session.teacherName && ` · ${session.teacherName}`}
              </span>
              <span className="ml-auto flex gap-2 text-xs font-medium" data-testid="board-summary">
                <span className="rounded-full bg-emerald-500/10 px-2 py-0.5 text-emerald-700 dark:text-emerald-300">등원 {summary.arrived}</span>
                <span className="rounded-full bg-foreground/5 px-2 py-0.5 text-muted-foreground">아직 안 옴 {summary.notYet}</span>
                {summary.notArrived > 0 && <span className="rounded-full bg-amber-500/10 px-2 py-0.5 text-amber-700 dark:text-amber-300">미등원 {summary.notArrived}</span>}
                {summary.late > 0 && <span className="rounded-full bg-amber-500/10 px-2 py-0.5 text-amber-700 dark:text-amber-300">지각 {summary.late}</span>}
                {summary.absent > 0 && <span className="rounded-full bg-destructive/10 px-2 py-0.5 text-destructive">결석 {summary.absent}</span>}
              </span>
            </header>
            {session.students.length === 0 && <p className="text-sm text-muted-foreground">수강 학생이 없어요.</p>}
            <ul className="grid gap-1.5 sm:grid-cols-2">
              {session.students.map((s) => (
                <li key={s.studentId} className="flex items-center gap-2 rounded-xl bg-foreground/[0.03] px-3 py-2 text-sm">
                  <span className="font-medium">{s.name}</span>
                  <span className="text-xs text-muted-foreground">{gradeLabel(s.grade)}</span>
                  {s.groupName && <span className="rounded-md bg-foreground/5 px-1.5 py-0.5 text-xs" data-testid="board-group">{s.groupName}</span>}
                  <span className={`ml-auto text-xs tabular-nums ${s.presence.state === 'IN_ACADEMY'
                    ? 'font-medium text-emerald-700 dark:text-emerald-300' : 'text-muted-foreground'}`} data-testid="presence">
                    {presenceLabel(s.presence)}
                  </span>
                  <AttendanceChip attendance={s.attendance} />
                </li>
              ))}
            </ul>
          </section>
        );
      })}
    </div>
  );
}
