import { useCallback, useEffect, useState } from 'react';
import { RefreshCw } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import { getTodayBoard, type TodayBoard } from '@/api/studentAttendance';
import { AttendanceChip } from '@/components/academy/attendance-chip';
import { Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { gradeLabel, hhmm } from '@/lib/academy';
import { dayLabel } from '@/lib/schedule';
import { presenceLabel, sessionSummary } from '@/lib/studentAttendance';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const REFRESH_MS = 30_000;

/**
 * 오늘 출석 보드: 수업(반·시간)마다 학생별 지금 상태(학원에 있음·하원함·아직 안 옴)와 그 수업 판정 배지.
 * 위 숫자: 등원(오늘 방문 있음) / 아직 안 옴 / 미등원(수업 시작 후 미연결) / 지각. 강사는 담당 반만 온다 (서버).
 * 태블릿 입력이 바로 보이게 30초마다 다시 불러온다
 */
export function TodayBoardPanel({ storeId }: { storeId: number }) {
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
    <Panel title={board ? `오늘 출석 · ${dayLabel(board.date)}` : '오늘 출석'}
      action={<button type="button" className={buttonStyles.secondary} onClick={refresh} aria-label="새로고침">
        <RefreshCw className="h-4 w-4" />
      </button>}>
      <FormError message={error?.message} details={error?.details} />
      {board === null && !error && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
      {board && <TodayBoardView board={board} />}
    </Panel>
  );
}

export function TodayBoardView({ board }: { board: TodayBoard }) {
  if (board.sessions.length === 0) return <p className="text-sm text-muted-foreground">오늘은 수업이 없어요.</p>;
  return (
    <div className="flex flex-col gap-4">
      {board.sessions.map((session) => {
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
              </span>
            </header>
            {session.students.length === 0 && <p className="text-sm text-muted-foreground">수강 학생이 없어요.</p>}
            <ul className="grid gap-1.5 sm:grid-cols-2">
              {session.students.map((s) => (
                <li key={s.studentId} className="flex items-center gap-2 rounded-xl bg-foreground/[0.03] px-3 py-2 text-sm">
                  <span className="font-medium">{s.name}</span>
                  <span className="text-xs text-muted-foreground">{gradeLabel(s.grade)}</span>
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
