import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import { AlertTriangle, ChevronLeft, ChevronRight, Lock, Wallet } from 'lucide-react';
import { revertRecord } from '@/api/attendance';
import {
  cancelClosing, closeMonth, getClosingMonth, type ClosingMonth, type ClosingPayrollWarning, type CorrectedRecord,
} from '@/api/closing';
import type { ErrorView } from '@/api/errorMessage';
import type { Swap } from '@/api/swap';
import { RewardReview } from '@/components/attendance/reward-review';
import { useCorrectionErrorHandler } from '@/components/attendance/use-correction-error';
import { StatusBadge } from '@/components/attendance/work-badges';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { clockTime } from '@/lib/attendance';
import { addMonths, monthLabel, monthOf } from '@/lib/calendar';
import { dateTimeLabel, totalMissingClockOuts } from '@/lib/closing';
import { closingWarningMessage } from '@/lib/payroll';
import { rangeLabel, reasonLabel } from '@/lib/correction';
import { dayLabel, hoursLabel, seoulToday, shiftLabel } from '@/lib/schedule';
import { swapShiftLabel, swapStatusLabel } from '@/lib/swap';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { josa } from '@/lib/orgTerms';
import { MD_QUERY, useMediaQuery } from '@/lib/useMediaQuery';
import { useOrgTerms } from '@/lib/useOrgTerms';

/**
 * 근태 마감: 월 선택 → 직원별 요약 미리보기 → 확인 후 마감.
 * 마감·취소 버튼은 OWNER에게만 보인다 (최종 판단은 서버). 기본 월은 지난달.
 * 마감 전 달에는 수정된 출퇴근 기록(원본·수정 시각·사유)과 되돌리기, 승인 대기 요청 안내를 보인다.
 * canRevert(memberId): 그 직원 기록을 되돌릴 수 있는지 (매니저는 사장님 기록 불가)
 */
export function ClosingPanel({ storeId, isOwner, canRevert, onShowPending }: {
  storeId: number;
  isOwner: boolean;
  canRevert: (memberId: number) => boolean;
  onShowPending: () => void;
}) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const handleCorrectionError = useCorrectionErrorHandler();
  const [notice, setNotice] = useState<string | null>(null);
  const [month, setMonth] = useState(() => addMonths(monthOf(seoulToday()), -1));
  const [data, setData] = useState<ClosingMonth | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [busy, setBusy] = useState(false);
  const [confirm, confirmDialog] = useConfirm();

  useEffect(() => {
    let ignore = false;
    getClosingMonth(storeId, month)
      .then((result) => !ignore && setData(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, month]);

  const moveTo = (target: string) => {
    setError(null);
    setNotice(null);
    setData(null);
    setMonth(target);
  };

  const revert = async (record: CorrectedRecord) => {
    const ok = await confirm(record.source === 'MANUAL'
      ? { title: `${record.memberName}님이 나중에 추가한 기록을 무효 처리할까요?`, description: '이력은 남아요.', confirmLabel: '무효 처리' }
      : {
        title: `${record.memberName}님 기록을 처음 찍은 시각으로 되돌릴까요?`,
        description: `처음 찍은 시각: ${rangeLabel(record.originalClockInAt, record.originalClockOutAt)}`,
        confirmLabel: '되돌리기',
      });
    if (!ok) return;
    setError(null);
    setNotice(null);
    setBusy(true);
    try {
      const result = await revertRecord(storeId, record.attendanceId);
      setNotice(result.voided ? '추가한 기록을 무효 처리했어요.' : '처음 찍은 시각으로 되돌렸어요.');
    } catch (e) {
      const message = handleCorrectionError(e);
      if (message) setError({ message, details: [] });
    } finally {
      setBusy(false);
      getClosingMonth(storeId, month).then(setData).catch(() => undefined);
    }
  };

  const run = useCallback(async (action: () => Promise<ClosingMonth>) => {
    setError(null);
    setBusy(true);
    try {
      setData(await action());
    } catch (e) {
      setError(handleError(e));
      // 진행 중 근무가 새로 생겼을 수 있으니 미리보기를 다시 불러온다
      getClosingMonth(storeId, month).then(setData).catch(() => undefined);
    } finally {
      setBusy(false);
    }
  }, [handleError, storeId, month]);

  // 마감·마감 취소는 되돌리기 어려운 큰 동작이라 빨간 확인 버튼
  const close = async () => {
    if (!(await confirm({
      title: `${monthLabel(month)} 근태를 마감할까요?`,
      description: '마감하면 이 달의 일정을 등록·수정·삭제할 수 없고, 지금 요약이 보상 판정 기준으로 저장돼요. '
        + `시급을 정한 ${josa(terms.member, '은')} 이 달 급여가 확정되고 임금명세서가 만들어져요.`,
      confirmLabel: '마감하기',
      danger: true,
    }))) return;
    void run(() => closeMonth(storeId, month));
  };

  const cancel = async () => {
    if (!(await confirm({
      title: `${monthLabel(month)} 마감을 취소할까요?`,
      description: `취소 이력은 남아요. 이 달 임금명세서도 취소돼 ${terms.member}에게 보이지 않아요.`,
      confirmLabel: '마감 취소',
      danger: true,
    }))) return;
    void run(() => cancelClosing(storeId, month));
  };

  const action = (
    <div className="flex flex-wrap items-center gap-2">
      <div className="flex items-center gap-1">
        <button type="button" aria-label="이전 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, -1))}>
          <ChevronLeft className="h-4 w-4" />
        </button>
        <span data-testid="closing-month" className="min-w-24 text-center text-sm font-semibold tabular-nums">{monthLabel(month)}</span>
        <button type="button" aria-label="다음 달" className={buttonStyles.secondary} onClick={() => moveTo(addMonths(month, 1))}>
          <ChevronRight className="h-4 w-4" />
        </button>
      </div>
    </div>
  );

  const missing = data ? totalMissingClockOuts(data.summaries) : 0;

  return (
    <Section title="근태 마감" action={action}>
      <div className="flex flex-col gap-5">
        {confirmDialog}
        <FormError message={error?.message} details={error?.details} />
        {notice && <p role="status" className="text-sm text-violet-600">{notice}</p>}
        {data === null && !error && <LoadingBlock />}
        {data && (
          <>
            <StatusLine data={data} isOwner={isOwner} busy={busy} onClose={close} onCancel={cancel} />

            {data.status === 'CLOSED' && (
              <RewardReview key={data.closing?.closingId} storeId={storeId} month={month} isOwner={isOwner}
                onChanged={() => getClosingMonth(storeId, month).then(setData).catch(() => undefined)} />
            )}

            {data.blockers.length > 0 && (
              <div role="alert" className="flex flex-col gap-2 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
                <p className="flex items-center gap-1.5 font-medium">
                  <AlertTriangle className="h-4 w-4" /> 아직 끝나지 않은 근무 {data.blockers.length}건이 있어 마감할 수 없어요.
                </p>
                <p className="text-xs">퇴근하거나 퇴근 가능 시간(일정 종료 6시간 뒤, 일정 외 근무는 출근 16시간 뒤)이 지나면 마감할 수 있어요.</p>
                <ul className="flex flex-col gap-1">
                  {data.blockers.map((b) => (
                    <li key={`${b.scheduleId ?? 'u'}-${b.attendanceId ?? 'n'}`} className="flex flex-wrap items-center gap-1.5">
                      <span className="font-medium">{b.memberName}</span>
                      <StatusBadge status={b.status} />
                      <span className="tabular-nums text-xs">
                        {b.scheduledStartAt && b.scheduledEndAt ? shiftLabel(b.scheduledStartAt, b.scheduledEndAt) : '일정 외 근무'}
                        {b.clockInAt && ` · 출근 ${clockTime(b.clockInAt)}`}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            {data.status !== 'CLOSED' && data.pendingCorrectionCount > 0 && (
              <div role="alert" data-testid="pending-corrections-warning"
                className="flex flex-wrap items-center gap-3 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
                <span className="flex items-center gap-1.5 font-medium">
                  <AlertTriangle className="h-4 w-4" /> 승인 대기 {data.pendingCorrectionCount}건이 있어요. 승인하거나 거절해야 마감할 수 있어요.
                </span>
                <button type="button" className="font-medium underline" onClick={onShowPending}>승인 대기 보기</button>
              </div>
            )}

            {data.status !== 'CLOSED' && data.payrollWarnings.length > 0 && (
              <PayrollWarnings storeId={storeId} warnings={data.payrollWarnings} />
            )}

            {data.status !== 'CLOSED' && missing > 0 && (
              <p data-testid="missing-warning" className="rounded-2xl bg-destructive/10 px-4 py-3 text-sm text-destructive">
                미퇴근 기록 {missing}건이 있어요. 미퇴근은 실근무 0분으로 집계되고, 마감 후에는 바뀌지 않아요.
              </p>
            )}

            <SummaryTable data={data} />
            {data.swaps.length > 0 && <SwapHistoryTable swaps={data.swaps} />}
            {data.corrections.length > 0 && (
              <Corrections records={data.corrections} busy={busy} canRevert={canRevert} onRevert={(r) => void revert(r)} />
            )}
            <History data={data} />
          </>
        )}
      </div>
    </Section>
  );
}

/**
 * 마감하면 확정될 급여의 경고 (사장님에게만 온다). 매장 규모 미선택(blocking)이면 마감할 수 없어 설정 바로가기를,
 * 나머지(퇴근 누락 추정·시급 없음·최저임금 미달)는 막지 않고 알려만 준다
 */
export function PayrollWarnings({ storeId, warnings }: { storeId: number; warnings: ClosingPayrollWarning[] }) {
  const terms = useOrgTerms();
  const blocking = warnings.filter((w) => w.blocking);
  const others = warnings.filter((w) => !w.blocking);
  return (
    <div data-testid="payroll-warnings" className="flex flex-col gap-2">
      {blocking.length > 0 && (
        <div role="alert" className="flex flex-wrap items-center gap-3 rounded-2xl bg-destructive/10 px-4 py-3 text-sm text-destructive">
          <span className="flex items-center gap-1.5 font-medium">
            <AlertTriangle className="h-4 w-4" /> {closingWarningMessage(blocking[0])}
          </span>
          <Link to={`/stores/${storeId}/manage#pay-settings`} className="font-medium underline">{terms.org} 급여 설정으로 가기</Link>
        </div>
      )}
      {others.length > 0 && (
        <div className="flex flex-col gap-1.5 rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-800 dark:text-amber-300">
          <p className="flex items-center gap-1.5 font-medium"><Wallet className="h-4 w-4" /> 급여 확인 (마감은 할 수 있어요)</p>
          <ul className="flex list-disc flex-col gap-0.5 pl-5">
            {others.map((w) => <li key={`${w.code}-${w.memberId ?? 'store'}`}>{closingWarningMessage(w)}</li>)}
          </ul>
        </div>
      )}
    </div>
  );
}

function StatusLine({ data, isOwner, busy, onClose, onCancel }: {
  data: ClosingMonth;
  isOwner: boolean;
  busy: boolean;
  onClose: () => void;
  onCancel: () => void;
}) {
  if (data.status === 'CLOSED' && data.closing) {
    return (
      <div className="flex flex-wrap items-center gap-3">
        <span data-testid="closed-badge" className="flex items-center gap-1 rounded-full bg-violet-500/10 px-3 py-1 text-sm font-medium text-violet-700 dark:text-violet-300">
          <Lock className="h-3.5 w-3.5" /> 마감됨
        </span>
        <span className="text-sm text-muted-foreground">
          {dateTimeLabel(data.closing.closedAt)} · {data.closing.closedByName}
        </span>
        {isOwner && data.cancelable && (
          <button type="button" disabled={busy} className={buttonStyles.danger} onClick={onCancel}>
            {busy ? '처리 중...' : '마감 취소'}
          </button>
        )}
        {isOwner && !data.cancelable && (data.rewards?.approved ?? 0) > 0 && (
          <span className="text-xs text-muted-foreground">보상이 지급된 마감은 취소할 수 없어요.</span>
        )}
      </div>
    );
  }
  if (data.status === 'NOT_ENDED') {
    return <p className="text-sm text-muted-foreground">이번 달과 이후 달은 달이 끝난 뒤 마감할 수 있어요. 아래는 지금까지의 요약이에요.</p>;
  }
  return (
    <div className="flex flex-wrap items-center gap-3">
      <span className="text-sm text-muted-foreground">마감 전 미리보기 · 마감하면 이 요약이 그대로 저장돼요.</span>
      {isOwner && (
        <button type="button" disabled={busy || !data.closable} className={buttonStyles.primarySmall} onClick={onClose}>
          {busy ? '처리 중...' : '마감하기'}
        </button>
      )}
    </div>
  );
}

const COLUMNS: { label: string; value: (s: ClosingMonth['summaries'][number]) => string | number }[] = [
  { label: '일정', value: (s) => s.scheduleCount },
  { label: '출근일', value: (s) => s.workDayCount },
  { label: '실근무', value: (s) => hoursLabel(s.workMinutes) },
  { label: '지각', value: (s) => s.lateCount },
  { label: '조퇴', value: (s) => s.earlyLeaveCount },
  { label: '결근', value: (s) => s.absentCount },
  { label: '미퇴근', value: (s) => s.missingClockOutCount },
  { label: '일정 외', value: (s) => s.unscheduledCount },
  // 받음 옆 괄호는 그중 퇴근까지 마친 건수 (대타 보상 기준)
  { label: '대타 보냄 / 받음(완료)', value: (s) => `${s.swapSentCount} / ${s.swapTakenCount}(${s.swapCoveredCount})` },
];

/**
 * 근태 마감 요약. md(768px) 미만이면 표 대신 카드(이름 + 실근무, 보조 줄에 횟수들). 설계 3.5.
 * useMediaQuery는 첫 렌더부터 실제 폭을 읽어 깜빡이지 않고, matchMedia가 없으면 표
 */
export function SummaryTable({ data }: { data: ClosingMonth }) {
  const terms = useOrgTerms();
  const wide = useMediaQuery(MD_QUERY, true);
  if (data.summaries.length === 0) {
    return <p className="text-sm text-muted-foreground">이 달에 근무 일정이나 출근 기록이 없어요.</p>;
  }
  if (!wide) {
    return (
      <ul className="flex flex-col divide-y divide-border" data-testid="closing-summary-cards">
        {data.summaries.map((s) => (
          <li key={s.memberId} data-testid="closing-summary-card" className="flex flex-col gap-1 py-3 text-sm">
            <span className="flex items-baseline justify-between gap-2">
              <span className="font-medium">
                {s.memberName}
                {s.memberStatus === 'LEFT' && <span className="ml-1.5 text-xs font-normal text-muted-foreground">퇴사</span>}
              </span>
              <span className="shrink-0 font-semibold tabular-nums">{hoursLabel(s.workMinutes)}</span>
            </span>
            <span className="flex flex-wrap gap-x-2 gap-y-0.5 text-xs tabular-nums text-muted-foreground">
              <span>일정 {s.scheduleCount} · 출근일 {s.workDayCount}</span>
              <span>지각 {s.lateCount} · 조퇴 {s.earlyLeaveCount} · 결근 {s.absentCount}</span>
              <span className={s.missingClockOutCount > 0 ? 'font-semibold text-destructive' : ''}>미퇴근 {s.missingClockOutCount}</span>
              <span>일정 외 {s.unscheduledCount}</span>
              <span>대타 보냄 {s.swapSentCount} / 받음 {s.swapTakenCount}(완료 {s.swapCoveredCount})</span>
            </span>
          </li>
        ))}
      </ul>
    );
  }
  return (
    <div className="overflow-x-auto">
      <table className="w-full min-w-[48rem] border-collapse text-sm">
        <thead>
          <tr className="text-left text-muted-foreground">
            <th className="p-2 font-medium">{terms.member}</th>
            {COLUMNS.map((c) => <th key={c.label} className="p-2 text-right font-medium">{c.label}</th>)}
          </tr>
        </thead>
        <tbody>
          {data.summaries.map((s) => (
            <tr key={s.memberId} data-testid="closing-summary-row" className="border-t border-border">
              <td className="p-2 font-medium">
                {s.memberName}
                {s.memberStatus === 'LEFT' && <span className="ml-1.5 text-xs font-normal text-muted-foreground">퇴사</span>}
              </td>
              {COLUMNS.map((c) => (
                <td key={c.label} className={`p-2 text-right tabular-nums ${
                  c.label === '미퇴근' && s.missingClockOutCount > 0 ? 'font-semibold text-destructive' : ''
                }`}>
                  {c.value(s)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

// 수정된 기록: 원본 시각과 수정 시각을 나란히, 마지막 반영의 사유와 한 사람, 되돌리기
function Corrections({ records, busy, canRevert, onRevert }: {
  records: CorrectedRecord[];
  busy: boolean;
  canRevert: (memberId: number) => boolean;
  onRevert: (record: CorrectedRecord) => void;
}) {
  const terms = useOrgTerms();
  return (
    <section className="flex flex-col gap-2">
      <h3 data-testid="corrections-title" className="text-sm font-semibold">수정한 기록 {records.length}건</h3>
      <ScrollableTable>
        <table className="w-full min-w-[48rem] border-collapse text-sm">
          <thead>
            <tr className="text-left text-muted-foreground">
              <th className="p-2 font-medium">날짜</th>
              <th className="p-2 font-medium">{terms.member}</th>
              <th className="p-2 font-medium">처음 찍은 시각</th>
              <th className="p-2 font-medium">수정된 시각</th>
              <th className="p-2 font-medium">사유</th>
              <th className="p-2 font-medium">수정한 사람</th>
              <th className="p-2 font-medium"><span className="sr-only">되돌리기</span></th>
            </tr>
          </thead>
          <tbody>
            {records.map((r) => (
              <tr key={r.attendanceId} data-testid="correction-row" className="border-t border-border">
                <td className="whitespace-nowrap p-2">{dayLabel(r.attributedDate)}</td>
                <td className="whitespace-nowrap p-2 font-medium">{r.memberName}</td>
                <td className="whitespace-nowrap p-2 tabular-nums text-muted-foreground">
                  {r.source === 'MANUAL' ? '없음 (추가한 기록)' : rangeLabel(r.originalClockInAt, r.originalClockOutAt)}
                </td>
                <td className="whitespace-nowrap p-2 tabular-nums font-medium">{rangeLabel(r.clockInAt, r.clockOutAt)}</td>
                <td className="p-2 text-muted-foreground">{reasonLabel(r.reasonCode, r.reasonText)}</td>
                <td className="whitespace-nowrap p-2 text-muted-foreground">
                  {r.correctedByName ? `${r.correctedByName} (${terms.role[r.correctedByRole!]})` : '-'}
                </td>
                <td className="whitespace-nowrap p-2 text-right">
                  {canRevert(r.memberId) && (
                    <button type="button" disabled={busy} className={buttonStyles.danger} onClick={() => onRevert(r)}>
                      {r.source === 'MANUAL' ? '무효 처리' : '되돌리기'}
                    </button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </ScrollableTable>
    </section>
  );
}

/** 대타 내역: 이 달 확정(TAKEN)·되돌린(REVERTED) 대타, 근무 시작순 */
export function SwapHistoryTable({ swaps }: { swaps: Swap[] }) {
  return (
    <section className="flex flex-col gap-2">
      <h3 data-testid="swaps-title" className="text-sm font-semibold">대타 내역 {swaps.length}건</h3>
      <ScrollableTable>
        <table className="w-full min-w-[40rem] border-collapse text-sm">
          <thead>
            <tr className="text-left text-muted-foreground">
              <th className="p-2 font-medium">날짜·시간</th>
              <th className="p-2 font-medium">원래 → 받은 사람</th>
              <th className="p-2 font-medium">상태</th>
              <th className="p-2 font-medium">올린 사람</th>
            </tr>
          </thead>
          <tbody>
            {swaps.map((s) => (
              <tr key={s.swapId} data-testid="swap-row" className="border-t border-border">
                <td className="whitespace-nowrap p-2 tabular-nums">{swapShiftLabel(s.shiftStartAt, s.shiftEndAt)}</td>
                <td className="whitespace-nowrap p-2 font-medium">{s.originalMemberName} → {s.takerMemberName ?? '-'}</td>
                <td className="whitespace-nowrap p-2">
                  {swapStatusLabel(s)}
                  {s.status === 'REVERTED' && s.revertedByName && (
                    <span className="text-muted-foreground"> · {s.revertedByName}</span>
                  )}
                </td>
                <td className="whitespace-nowrap p-2 text-muted-foreground">{s.requestedByName ?? '-'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </ScrollableTable>
    </section>
  );
}

function History({ data }: { data: ClosingMonth }) {
  if (data.history.length === 0) return null;
  return (
    <section className="flex flex-col gap-1.5">
      <h3 className="text-sm font-medium text-muted-foreground">마감 이력</h3>
      <ul className="flex flex-col gap-1 text-sm">
        {data.history.map((h) => (
          <li key={h.closingId} data-testid="closing-history" className="tabular-nums">
            마감 {dateTimeLabel(h.closedAt)} · {h.closedByName}
            {h.cancelledAt && (
              <span className="text-muted-foreground"> → 취소 {dateTimeLabel(h.cancelledAt)} · {h.cancelledByName}</span>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}

/**
 * 모바일에서 가로로 밀리는 표 (수정한 기록·대타 내역은 이번에 카드로 바꾸지 않는다).
 * md(768px) 미만에서만 "옆으로 밀어 보기" 안내와 오른쪽 가장자리 그림자를 보여 밀 수 있다는 걸 알린다
 */
function ScrollableTable({ children }: { children: React.ReactNode }) {
  return (
    <div className="flex flex-col gap-1">
      <p data-testid="scroll-hint" className="text-xs text-muted-foreground md:hidden">옆으로 밀어 보기 →</p>
      <div className="relative">
        <div className="overflow-x-auto">{children}</div>
        <div aria-hidden="true" data-testid="scroll-shadow"
          className="pointer-events-none absolute inset-y-0 right-0 w-6 bg-gradient-to-l from-background to-transparent md:hidden" />
      </div>
    </div>
  );
}
