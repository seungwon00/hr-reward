import { useEffect, useState } from 'react';
import type { ErrorView } from '@/api/errorMessage';
import {
  cancelStudentClosing, closeStudentMonth, getStudentClosing, getStudentClosings, type StudentClosing,
} from '@/api/studentPoints';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { previousMonth } from '@/lib/studentPoints';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';

const monthLabel = (month: string) => `${month.slice(0, 4)}년 ${Number(month.slice(5))}월`;

/**
 * 학생 월 마감: 끝난 달만. 학생별 출석 요약을 남기고 개근 보상을 적립한다.
 * 마감된 달은 출석을 고칠 수 없고, 취소하면 개근 적립도 되돌린다 (직원 근태 마감과 별개)
 */
export function StudentClosingPanel({ storeId, today }: { storeId: number; today: string }) {
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [closings, setClosings] = useState<StudentClosing[] | null>(null);
  const [opened, setOpened] = useState<StudentClosing | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);
  const target = previousMonth(today);

  useEffect(() => {
    let ignore = false;
    getStudentClosings(storeId)
      .then((result) => !ignore && setClosings(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, version]);

  const run = async (action: () => Promise<StudentClosing | null>) => {
    setBusy(true);
    setError(null);
    try {
      setOpened(await action());
      setVersion((v) => v + 1);
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const activeTarget = closings?.find((c) => c.month === target && c.cancelledAt === null);

  const close = async () => {
    if (!(await confirm({
      title: `${monthLabel(target)} 학생 출석을 마감할까요?`,
      description: '마감하면 그달 출석은 고칠 수 없고, 개근한 학생에게 개근 보상이 적립돼요. 나중에 취소할 수 있어요.',
      confirmLabel: '마감',
    }))) return;
    void run(() => closeStudentMonth(storeId, target));
  };

  const cancel = async (month: string) => {
    if (!(await confirm({
      title: `${monthLabel(month)} 마감을 취소할까요?`,
      description: '그달 출석을 다시 고칠 수 있게 되고, 마감 때 적립한 개근 포인트는 되돌려요.',
      confirmLabel: '마감 취소', danger: true,
    }))) return;
    void run(async () => {
      await cancelStudentClosing(storeId, month);
      return null;
    });
  };

  return (
    <Section title="학생 월 마감" description="끝난 달만 마감할 수 있어요. 마감하면 개근한 학생에게 개근 보상이 적립돼요."
      action={!activeTarget && (
        <button type="button" disabled={busy || closings === null} className={buttonStyles.primarySmall}
          onClick={() => void close()}>{monthLabel(target)} 마감</button>
      )}>
      {confirmDialog}
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        {closings === null && !error && <LoadingBlock lines={2} />}
        {closings?.length === 0 && (
          <EmptyState title="아직 마감한 달이 없어요" description={`${monthLabel(target)}이 끝났으면 위 버튼으로 마감하세요.`} />
        )}
        <ul className="flex flex-col gap-2 text-sm">
          {closings?.map((c) => (
            <li key={c.closingId} className={`flex flex-wrap items-center gap-3 rounded-2xl border border-border px-4 py-2 ${c.cancelledAt ? 'opacity-60' : ''}`}>
              <span className="font-medium">{monthLabel(c.month)}</span>
              <span className="text-xs text-muted-foreground">
                {c.cancelledAt ? `취소됨 · ${c.cancelledByName ?? ''}` : `마감 · ${c.closedByName}`}
              </span>
              {!c.cancelledAt && (
                <span className="ml-auto flex gap-1.5">
                  <button type="button" disabled={busy} className={buttonStyles.secondary}
                    onClick={() => void run(() => getStudentClosing(storeId, c.month))}>요약</button>
                  <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => void cancel(c.month)}>마감 취소</button>
                </span>
              )}
            </li>
          ))}
        </ul>
        {opened && <ClosingSummaryTable closing={opened} />}
      </div>
    </Section>
  );
}

/** 월 마감 요약: md 이상 표, 그보다 좁으면 학생마다 카드 (설계 ui-refresh 3.5. 같은 데이터, 이름 → 출석 숫자 → 나머지) */
export function ClosingSummaryTable({ closing }: { closing: StudentClosing }) {
  return (
    <div className="flex flex-col gap-2" data-testid="closing-summary">
      <p className="font-semibold md:hidden">{monthLabel(closing.month)} 요약</p>
      <ul className="flex flex-col gap-2 text-sm md:hidden" data-testid="closing-summary-cards">
        {closing.summaries.length === 0 && <li className="text-muted-foreground">이 달에 수업한 학생이 없어요</li>}
        {closing.summaries.map((s) => (
          <li key={s.studentId} className="flex flex-col gap-1 rounded-2xl border border-border px-4 py-3">
            <span className="flex items-baseline justify-between gap-2">
              <span className="font-medium">{s.name}{s.perfect && <span className="ml-1.5 text-xs font-medium text-accent-strong">🏅 개근</span>}</span>
              <span className="tabular-nums">출석 <strong className="font-semibold">{s.attendedCount}</strong>/{s.sessionCount}</span>
            </span>
            <span className="text-xs tabular-nums text-muted-foreground">
              지각 {s.lateCount} · 조퇴 {s.earlyLeaveCount} · 결석 {s.absentCount} · 사유 결석 {s.excusedCount}
            </span>
          </li>
        ))}
      </ul>
      <div className="hidden overflow-x-auto md:block">
      <table className="w-full text-sm">
        <caption className="mb-2 text-left font-semibold">{monthLabel(closing.month)} 요약</caption>
        <thead className="text-xs text-muted-foreground">
          <tr>
            <th scope="col" className="p-2 text-left">학생</th>
            <th scope="col" className="p-2">수업</th>
            <th scope="col" className="p-2">출석</th>
            <th scope="col" className="p-2">지각</th>
            <th scope="col" className="p-2">조퇴</th>
            <th scope="col" className="p-2">결석</th>
            <th scope="col" className="p-2">사유 결석</th>
            <th scope="col" className="p-2">개근</th>
          </tr>
        </thead>
        <tbody className="tabular-nums">
          {closing.summaries.length === 0 && (
            <tr className="border-t border-border">
              <td colSpan={8} className="p-4 text-center text-muted-foreground">이 달에 수업한 학생이 없어요</td>
            </tr>
          )}
          {closing.summaries.map((s) => (
            <tr key={s.studentId} className="border-t border-border text-center">
              <td className="p-2 text-left font-medium">{s.name}</td>
              <td className="p-2">{s.sessionCount}</td>
              <td className="p-2">{s.attendedCount}</td>
              <td className="p-2">{s.lateCount}</td>
              <td className="p-2">{s.earlyLeaveCount}</td>
              <td className="p-2">{s.absentCount}</td>
              <td className="p-2">{s.excusedCount}</td>
              <td className="p-2">{s.perfect ? '🏅' : ''}</td>
            </tr>
          ))}
        </tbody>
      </table>
      </div>
    </div>
  );
}
