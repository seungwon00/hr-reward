import { useCallback, useEffect, useRef, useState } from 'react';
import { LogIn, LogOut } from 'lucide-react';
import { clockIn, clockOut, getMyToday, type WorkItem } from '@/api/attendance';
import type { ErrorView } from '@/api/errorMessage';
import { FlagBadges, StatusBadge } from '@/components/attendance/work-badges';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import {
  clockInButton, clockTime, itemDate, missedClockOuts, seoulNow, todayCard, todayListItems, willLinkSchedule,
} from '@/lib/attendance';
import { dayLabel, hoursLabel, monthDayLabel, scheduleLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

/** 일정 시간 (휴게 포함). 어제 시작한 야간 근무면 날짜를 붙인다: "12/23 23:48 ~ 익일 04:48" */
const scheduleOf = (item: WorkItem, now: string) => {
  if (!item.scheduledStartAt || !item.scheduledEndAt) return null;
  const label = scheduleLabel({ startAt: item.scheduledStartAt, endAt: item.scheduledEndAt, breakMinutes: item.breakMinutes ?? 0 });
  return itemDate(item) === now.slice(0, 10) ? label : `${monthDayLabel(itemDate(item))} ${label}`;
};

// 근무 화면(매장 "오늘" 요약의 매니저 내 출퇴근)의 오늘 출퇴근 카드. 출근·퇴근 후 onChanged로 내 근무 기록을 다시 불러오게 한다
export function TodayCard({ storeId, onChanged, title = '오늘 근무' }: {
  storeId: number;
  onChanged: () => void;
  /** 카드 제목. 매장 "오늘" 요약에서는 매니저 본인 것이라 "내 출퇴근" */
  title?: string;
}) {
  const handleError = useApiErrorHandler();
  const [items, setItems] = useState<WorkItem[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);
  // 버튼이 비활성화되기 전(다시 그리기 전)에 연달아 눌린 클릭도 막는다
  const busyRef = useRef(false);
  const [confirm, confirmDialog] = useConfirm();

  const load = useCallback(async () => setItems(await getMyToday(storeId)), [storeId]);

  useEffect(() => {
    let ignore = false;
    getMyToday(storeId)
      .then((result) => !ignore && setItems(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setItems([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const run = async (action: () => Promise<unknown>) => {
    if (busyRef.current) return;
    busyRef.current = true;
    setBusy(true);
    setError(null);
    try {
      await action();
      onChanged();
    } catch (e) {
      setError(handleError(e));
    } finally {
      // 실패해도 최신 상태(다른 기기에서 이미 출근 등)를 다시 보여 준다
      await load().catch(() => undefined);
      busyRef.current = false;
      setBusy(false);
    }
  };

  // 출근·퇴근 확인: 기록될 시각(지금)을 크게 보여 준다
  const confirmClock = (title: string, note: string, confirmLabel: string) => confirm({
    title, confirmLabel, description: <ClockConfirmBody time={clockTime(seoulNow())} note={note} />,
  });

  const onClockIn = async () => {
    if (items && !willLinkSchedule(items, seoulNow())
      && !(await confirmClock('일정 외 근무로 출근할까요?', '지금 시간에 해당하는 근무 일정이 없어요. 일정 외 근무로 기록돼요.', '출근하기'))) return;
    void run(() => clockIn(storeId));
  };

  const onStartUnscheduled = async () => {
    if (!(await confirmClock('일정 외 근무로 출근할까요?', '오늘 남은 근무 일정이 없어요. 일정 외 근무로 기록돼요.', '출근하기'))) return;
    void run(() => clockIn(storeId));
  };

  const onClockOut = async () => {
    if (!(await confirmClock('퇴근할까요?', '지금 시각으로 퇴근이 기록돼요.', '퇴근하기'))) return;
    void run(() => clockOut(storeId));
  };

  if (items === null) {
    return <Section title={title}><LoadingBlock lines={2} /></Section>;
  }

  const card = todayCard(items);
  const now = seoulNow();
  const missed = missedClockOuts(items);
  const listed = todayListItems(items);

  return (
    <Section title={title}>
      <div className="flex flex-col gap-5">
        {confirmDialog}
        {missed.map((m) => (
          <p key={m.attendanceId} role="alert" data-testid="missed-clock-out"
            className="rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-700 dark:text-amber-400">
            {dayLabel(itemDate(m))} {m.clockInAt && clockTime(m.clockInAt)} 출근 기록에 퇴근 기록이 없어요.
            관리자에게 기록 수정을 요청해 주세요.
          </p>
        ))}

        <div className="flex flex-wrap items-center justify-between gap-4">
          <div data-testid="today-status" className="flex flex-col gap-1.5">
            {card.kind === 'working' && (
              <>
                <p className="text-2xl font-light tracking-tight">
                  근무 중 <span className="tabular-nums text-violet-600">{clockTime(card.item.clockInAt!)}</span>부터
                </p>
                <div className="flex flex-wrap items-center gap-1.5 text-sm text-muted-foreground">
                  {scheduleOf(card.item, now) ? `일정 ${scheduleOf(card.item, now)}` : '일정 외 근무'}
                  <FlagBadges item={card.item} />
                </div>
              </>
            )}
            {card.kind === 'before' && (
              <>
                <p className="text-2xl font-light tracking-tight">출근 전</p>
                <p className="text-sm text-muted-foreground">
                  {card.next ? `${itemDate(card.next) === now.slice(0, 10) ? '오늘 ' : ''}일정 ${scheduleOf(card.next, now)}` : '오늘 남은 근무 일정이 없어요.'}
                </p>
              </>
            )}
            {card.kind === 'done' && (
              <>
                <p className="text-2xl font-light tracking-tight">퇴근 완료</p>
                <div className="flex flex-wrap items-center gap-1.5 text-sm text-muted-foreground">
                  <span className="tabular-nums">
                    {clockTime(card.last.clockInAt!)} ~ {clockTime(card.last.clockOutAt!)}
                    {card.last.workMinutes !== null && ` · 실근무 ${hoursLabel(card.last.workMinutes)}`}
                  </span>
                  <FlagBadges item={card.last} />
                </div>
              </>
            )}
          </div>

          {card.kind === 'working' && (
            <button type="button" disabled={busy} onClick={onClockOut}
              className={`${buttonStyles.primary} flex items-center gap-2`}>
              <LogOut className="h-4 w-4" /> {busy ? '처리 중...' : '퇴근하기'}
            </button>
          )}
          {clockInButton(card) === 'primary' && (
            <button type="button" disabled={busy} onClick={onClockIn}
              className={`${buttonStyles.primary} flex items-center gap-2`}>
              <LogIn className="h-4 w-4" /> {busy ? '처리 중...' : '출근하기'}
            </button>
          )}
          {clockInButton(card) === 'unscheduled' && (
            <button type="button" disabled={busy} onClick={onStartUnscheduled}
              className={`${buttonStyles.secondary} flex items-center gap-2`}>
              <LogIn className="h-4 w-4" /> {busy ? '처리 중...' : '일정 외 근무 시작'}
            </button>
          )}
        </div>

        {listed.length > 0 && (
          <ul data-testid="today-items" className="divide-y divide-border border-t border-border text-sm">
            {listed.map((i) => (
              <li key={`${i.scheduleId ?? 'u'}-${i.attendanceId ?? 'n'}`} className="flex flex-wrap items-center gap-2 py-2.5">
                <StatusBadge status={i.status} />
                <span className="tabular-nums">{scheduleOf(i, now) ?? '일정 외 근무'}</span>
                {i.clockInAt && (
                  <span className="tabular-nums text-muted-foreground">
                    출근 {clockTime(i.clockInAt)}{i.clockOutAt && ` · 퇴근 ${clockTime(i.clockOutAt)}`}
                  </span>
                )}
                <FlagBadges item={i} />
              </li>
            ))}
          </ul>
        )}

        <FormError message={error?.message} details={error?.details} />
      </div>
    </Section>
  );
}

/** 출근·퇴근 확인 다이얼로그 본문: 기록될 시각을 크게 */
function ClockConfirmBody({ time, note }: { time: string; note: string }) {
  return (
    <div className="flex flex-col gap-2">
      <p data-testid="clock-time" className="text-4xl font-semibold tabular-nums text-foreground">{time}</p>
      <p>{note}</p>
    </div>
  );
}
