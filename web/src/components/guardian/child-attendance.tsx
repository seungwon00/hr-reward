import { useEffect, useMemo, useState } from 'react';
import type { ChildAttendance, ChildSession } from '@/api/guardian';
import type { ErrorView } from '@/api/errorMessage';
import { AttendanceChip } from '@/components/academy/attendance-chip';
import { CalendarHeader } from '@/components/calendar/calendar-header';
import { MonthGrid } from '@/components/calendar/month-grid';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { hhmm } from '@/lib/academy';
import { monthLabel } from '@/lib/calendar';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { dayLabel } from '@/lib/schedule';
import { attendanceLabel, clockOf, SESSION_STATUS_TONE, shiftMonth, TONE_CLASS, type Tone } from '@/lib/studentAttendance';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const TONE_ORDER: Tone[] = ['bad', 'warn', 'good', 'muted'];
const DOT: Record<Tone, string> = {
  good: 'bg-emerald-500', warn: 'bg-amber-500', bad: 'bg-destructive', muted: 'bg-muted-foreground/50',
};

// 그날 가장 눈여겨볼 판정 색 (결석 > 지각·미등원 > 출석 > 수업 전)
const dayTone = (sessions: ChildSession[]): Tone | null => {
  const tones = sessions.map((s) => SESSION_STATUS_TONE[s.status]);
  return TONE_ORDER.find((t) => tones.includes(t)) ?? null;
};

/**
 * 학생의 이번 달 출석 달력 (보호자·학생 본인): 수업 회차별 판정과 등원·하원 시각. 날짜를 고르면 그날 수업·휴원이 아래에 나온다.
 * 원장 메모·무효 처리한 방문은 서버 응답에 없다.
 * load: 달(yyyy-MM)의 출석을 불러오는 함수 (보호자는 자녀 API, 학생은 /me/student API — 본문이 같다). 바뀌면 다시 불러오므로 고정된 함수를 넘긴다
 */
export function ChildAttendanceCalendar({ today, load }: { today: string; load: (month: string) => Promise<ChildAttendance> }) {
  const handleError = useApiErrorHandler();
  const [month, setMonth] = useState(today.slice(0, 7));
  const [selected, setSelected] = useState(today);
  const [data, setData] = useState<ChildAttendance | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    load(month)
      .then((result) => {
        if (ignore) return;
        setData(result);
        setError(null);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, load, month]);

  const byDate = useMemo(() => {
    const map = new Map<string, ChildSession[]>();
    for (const s of data?.month === month ? data.sessions : []) map.set(s.date, [...(map.get(s.date) ?? []), s]);
    return map;
  }, [data, month]);

  const go = (next: string) => {
    setMonth(next);
    setSelected(next === today.slice(0, 7) ? today : `${next}-01`);
  };

  const daySessions = byDate.get(selected) ?? [];
  const dayHolidays = (data?.holidays ?? []).filter((h) => h.date === selected);
  const lesson = ACADEMY_WORDS.lesson;

  return (
    <Section title="출석 달력">
      <div className="flex flex-col gap-4" data-testid="child-attendance">
        <CalendarHeader title={monthLabel(month)} prevLabel="이전 달" nextLabel="다음 달" todayLabel="이번 달"
          onPrev={() => go(shiftMonth(month, -1))} onNext={() => go(shiftMonth(month, 1))} onToday={() => go(today.slice(0, 7))}
          showToday={month !== today.slice(0, 7)} />
        <FormError message={error?.message} details={error?.details} />
        <MonthGrid month={month} today={today} label={`${monthLabel(month)} 출석 달력`} dimmed={data?.month !== month}
          selected={selected} onSelect={setSelected}
          cellLabel={(date) => {
            const sessions = byDate.get(date) ?? [];
            return `${dayLabel(date)}${date === today ? ' 오늘' : ''}${sessions.length > 0
              ? ` ${lesson} ${sessions.length}개 ${sessions.map((s) => attendanceLabel(s)).join(', ')}` : ''}`;
          }}
          tone={(date) => {
            const tone = dayTone(byDate.get(date) ?? []);
            return tone && tone !== 'muted' ? TONE_CLASS[tone] : undefined;
          }}
          chips={(date) => (byDate.get(date) ?? []).map((s) => (
            <span key={`${s.className}-${s.startTime}`} className="truncate text-[11px]">{s.className} {attendanceLabel(s)}</span>
          ))}
          dot={(date) => {
            const tone = dayTone(byDate.get(date) ?? []);
            return tone ? DOT[tone] : null;
          }} />
        <section className="flex flex-col gap-2" data-testid="child-attendance-day" aria-live="polite">
          <h3 className="text-sm font-semibold">{dayLabel(selected)}</h3>
          {dayHolidays.map((h) => (
            <p key={`${h.date}-${h.className}`} className="text-sm text-muted-foreground">
              {h.className ? `${h.className} 휴강` : '휴원'}{h.reason && ` · ${h.reason}`}
            </p>
          ))}
          {daySessions.length === 0 && dayHolidays.length === 0 && (
            <p className="text-sm text-muted-foreground">이날은 {lesson}이 없어요.</p>
          )}
          <ul className="flex flex-col gap-2">
            {daySessions.map((s) => (
              <li key={`${s.className}-${s.startTime}`} data-testid="child-session"
                className="flex flex-wrap items-center gap-2 rounded-2xl border border-border px-3 py-2 text-sm">
                <span className="font-medium">{s.className}</span>
                <span className="tabular-nums text-muted-foreground">{hhmm(s.startTime)}–{hhmm(s.endTime)}</span>
                <AttendanceChip attendance={s} />
                {s.checkInAt && (
                  <span className="text-xs text-muted-foreground sm:ml-auto">
                    {clockOf(s.checkInAt)} 등원{s.checkOutAt ? ` · ${clockOf(s.checkOutAt)} 하원` : ''}
                  </span>
                )}
              </li>
            ))}
          </ul>
        </section>
      </div>
    </Section>
  );
}
