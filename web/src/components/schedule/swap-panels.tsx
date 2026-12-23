import { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, ChevronDown, ChevronUp, Repeat } from 'lucide-react';
import type { ErrorView } from '@/api/errorMessage';
import {
  cancelSwap, getMySwaps, getOpenSwaps, getTakePreview, openSwap, takeSwap, type OpenSwap, type ScheduleSwap, type Swap,
} from '@/api/swap';
import { Section } from '@/components/ui/section';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { seoulNow } from '@/lib/attendance';
import { seoulToday } from '@/lib/schedule';
import {
  BLOCK_REASON_LABEL, canOpenSwap, swapHistoryRange, swapShiftLabel, swapStatusLabel, takeableCount, takeWithConfirm,
  type TakeConfirmContent,
} from '@/lib/swap';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { useOrgTerms } from '@/lib/useOrgTerms';

/**
 * 근무 화면 맨 위 "대타 구해요 N건" 배지. 누르면 열린 대타 목록을 펼친다.
 * N은 지금 받을 수 있는 건수라 0이면(내 근무·겹치는 근무뿐이어도) 배지를 숨긴다.
 * 받으면 onChanged로 내 일정·내역을 다시 불러온다
 */
export function OpenSwapsBadge({ storeId, refreshKey, onChanged }: {
  storeId: number;
  refreshKey: number;
  onChanged: () => void;
}) {
  const handleError = useApiErrorHandler();
  const [swaps, setSwaps] = useState<OpenSwap[] | null>(null);
  const [expanded, setExpanded] = useState(false);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [confirm, confirmDialog] = useConfirm();

  const reload = useCallback(async () => setSwaps(await getOpenSwaps(storeId)), [storeId]);

  useEffect(() => {
    let ignore = false;
    getOpenSwaps(storeId)
      .then((result) => !ignore && setSwaps(result))
      .catch((e: unknown) => {
        if (ignore) return;
        handleError(e);
        setSwaps([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, refreshKey]);

  const take = async (swap: OpenSwap) => {
    setNotice(null);
    setError(null);
    setBusyId(swap.swapId);
    try {
      const outcome = await takeWithConfirm(swap, {
        preview: (id) => getTakePreview(storeId, id),
        confirm: (content) => confirm({
          title: '이 근무를 가져올까요?',
          description: <TakeConfirmBody content={content} />,
          confirmLabel: '가져오기',
        }),
        take: (id) => takeSwap(storeId, id),
        reload,
      });
      if (outcome.kind === 'taken') {
        setNotice(`${swapShiftLabel(swap.shiftStartAt, swap.shiftEndAt)} 근무를 가져왔어요.`);
        onChanged();
      }
      if (outcome.kind === 'failed') setError({ message: outcome.message, details: [] });
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusyId(null);
    }
  };

  const count = swaps ? takeableCount(swaps) : 0;
  // 방금 받아서 0건이 돼도 결과 안내는 보여 준다
  if (count === 0 && !notice && !error) return null;

  return (
    <section data-testid="open-swaps" className="flex flex-col gap-3 rounded-3xl border border-amber-400/40 bg-amber-500/5 p-4">
      {confirmDialog}
      {count > 0 && (
        <button type="button" aria-expanded={expanded} onClick={() => setExpanded((v) => !v)}
          className="flex items-center justify-between gap-2 text-left">
          <span data-testid="open-swaps-badge" className="flex items-center gap-2 font-semibold text-amber-800 dark:text-amber-300">
            <Repeat className="h-4 w-4" /> 대타 구해요 {count}건
          </span>
          {expanded ? <ChevronUp className="h-4 w-4 text-muted-foreground" /> : <ChevronDown className="h-4 w-4 text-muted-foreground" />}
        </button>
      )}
      {notice && <p role="status" className="text-sm text-violet-600">{notice}</p>}
      <FormError message={error?.message} details={error?.details} />
      {expanded && count > 0 && swaps && (
        <ul className="divide-y divide-border">
          {swaps.map((s) => (
            <li key={s.swapId} data-testid="open-swap" className="flex flex-wrap items-center gap-x-3 gap-y-1 py-2.5">
              <span className="tabular-nums font-medium">{swapShiftLabel(s.shiftStartAt, s.shiftEndAt)}</span>
              <span className="text-sm text-muted-foreground">{s.originalMemberName}</span>
              <span className="ml-auto flex items-center gap-2">
                {s.blockReason && <span className="text-xs text-muted-foreground">{BLOCK_REASON_LABEL[s.blockReason]}</span>}
                <button type="button" disabled={!s.takeable || busyId !== null} className={buttonStyles.primarySmall}
                  onClick={() => void take(s)}>
                  {busyId === s.swapId ? '받는 중...' : '받기'}
                </button>
              </span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

/** 내가 올린·받은 대타와 상태. refreshKey가 바뀌면 다시 불러온다 */
export function MySwapHistory({ storeId, refreshKey }: { storeId: number; refreshKey: number }) {
  const handleError = useApiErrorHandler();
  const [swaps, setSwaps] = useState<Swap[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    const { from, to } = swapHistoryRange(seoulToday());
    getMySwaps(storeId, from, to)
      .then((result) => !ignore && setSwaps(result))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setSwaps([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, refreshKey]);

  return (
    <Section title="내 대타 내역" action={<span className="text-sm text-muted-foreground">지난 2주 ~ 앞으로 4주</span>}>
      <div className="flex flex-col gap-3">
        <FormError message={error?.message} details={error?.details} />
        {swaps === null && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {swaps?.length === 0 && !error && <p className="text-sm text-muted-foreground">올리거나 받은 대타가 없어요.</p>}
        {swaps && swaps.length > 0 && <SwapHistoryList swaps={swaps} />}
      </div>
    </Section>
  );
}

export function SwapHistoryList({ swaps }: { swaps: Swap[] }) {
  return (
    <ul className="divide-y divide-border">
      {swaps.map((s) => (
        <li key={s.swapId} data-testid="my-swap" className="flex flex-wrap items-center gap-x-3 gap-y-1 py-2.5 text-sm">
          <span className="tabular-nums font-medium">{swapShiftLabel(s.shiftStartAt, s.shiftEndAt)}</span>
          <span className="text-muted-foreground">
            {s.originalMemberName} → {s.takerMemberName ?? '아직 없음'}
          </span>
          <span className="ml-auto rounded-full bg-foreground/5 px-2 py-0.5 text-xs font-medium">{swapStatusLabel(s)}</span>
        </li>
      ))}
    </ul>
  );
}

/** 받기 확인 다이얼로그 본문: 근무 날짜·시간을 크게, 주휴·52시간 경고는 주황 박스로 */
export function TakeConfirmBody({ content }: { content: TakeConfirmContent }) {
  return (
    <div className="flex flex-col gap-3">
      <div className="rounded-2xl bg-foreground/5 px-4 py-3 text-foreground">
        <p data-testid="take-shift" className="text-2xl font-semibold tabular-nums">{content.shift}</p>
        <p className="mt-1 text-sm text-muted-foreground">{content.originalMemberName}님 근무를 가져와요. 받으면 바로 내 근무가 돼요.</p>
      </div>
      {content.warnings.map((w) => (
        <p key={w} data-testid="take-warning"
          className="flex items-start gap-2 rounded-2xl border border-amber-400/60 bg-amber-500/10 px-4 py-3 text-sm font-medium text-amber-800 dark:text-amber-300">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" /> {w}
        </p>
      ))}
    </div>
  );
}

/**
 * 내 근무 한 건의 대타 버튼: 구하는 중이면 "대타 구하는 중" + [취소], 시작 전이면 [대타 구하기].
 * 내 근무 일정의 목록 보기와 달력 상세가 같이 쓴다. 성공하면 onChanged, 실패하면 onError(안내 문구)
 */
export function MyShiftSwapActions({ storeId, schedule, onChanged, onError }: {
  storeId: number;
  schedule: { scheduleId: number; startAt: string; endAt: string; swap: ScheduleSwap | null };
  onChanged: () => void;
  onError: (error: ErrorView | null) => void;
}) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [busy, setBusy] = useState(false);
  const label = swapShiftLabel(schedule.startAt, schedule.endAt);
  const swap = schedule.swap;

  const run = async (ok: Promise<boolean>, action: () => Promise<unknown>) => {
    if (!(await ok)) return;
    onError(null);
    setBusy(true);
    try {
      await action();
      onChanged();
    } catch (e) {
      onError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const post = () => run(confirm({
    title: '대타를 구할까요?',
    description: <ShiftDescription shift={label} note={`같은 ${terms.org} 동료가 먼저 받으면 바로 그분 근무가 돼요.`} />,
    confirmLabel: '대타 구하기',
  }), () => openSwap(storeId, schedule.scheduleId));

  const cancel = (swapId: number) => run(confirm({
    title: '대타 구하기를 취소할까요?',
    description: <ShiftDescription shift={label} note="취소하면 동료 목록에서 사라져요." />,
    confirmLabel: '요청 취소',
    danger: true,
  }), () => cancelSwap(storeId, swapId));

  return (
    <span className="flex items-center gap-2">
      {confirmDialog}
      {swap?.status === 'OPEN' && (
        <>
          <span className="text-xs font-medium text-amber-700 dark:text-amber-400">대타 구하는 중</span>
          <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void cancel(swap.swapId)}>
            취소
          </button>
        </>
      )}
      {canOpenSwap(schedule, seoulNow()) && (
        <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void post()}>
          {busy ? '올리는 중...' : '대타 구하기'}
        </button>
      )}
    </span>
  );
}

/** 확인 다이얼로그 설명: 어느 근무인지 굵게 + 한 줄 안내 */
export function ShiftDescription({ shift, note }: { shift: string; note: string }) {
  return (
    <div className="flex flex-col gap-1">
      <p className="text-base font-semibold tabular-nums text-foreground">{shift}</p>
      <p>{note}</p>
    </div>
  );
}
