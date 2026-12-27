import React, { useEffect, useState } from 'react';
import { Link } from 'react-router';
import type { ErrorView } from '@/api/errorMessage';
import {
  adjustPoints, cancelExchangeCoupon, exchangePoints, getExchangeItems, getStudentBalances, getStudentPoints,
  type ExchangeItem, type LedgerEntry, type StudentBalance, type StudentPoints,
} from '@/api/studentPoints';
import { Field } from '@/components/academy/reward-rules-panel';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { EmptyRoster } from '@/components/illustrations/empty-roster';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { StatusNotice } from '@/components/ui/status-notice';
import { gradeLabel } from '@/lib/academy';
import { COUPON_STATUS_LABEL, formatCouponCode } from '@/lib/coupon';
import { dayLabel } from '@/lib/schedule';
import { josa } from '@/lib/orgTerms';
import { LEDGER_TYPE_LABEL, nearestProgress, nextGoalText, progressText, signedPoints } from '@/lib/studentPoints';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { usePrompt } from '@/lib/usePrompt';

const when = (value: string) => `${dayLabel(value.slice(0, 10))} ${value.slice(11, 16)}`;

/** 학생별 포인트: 잔액 목록 → 학생을 고르면 잔액·다음 목표·바꿀 수 있는 상품 버튼·진행·직접 지급/차감·교환 쿠폰·내역 */
export function StudentPointsPanel({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [students, setStudents] = useState<StudentBalance[] | null>(null);
  const [selected, setSelected] = useState<number | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    getStudentBalances(storeId)
      .then((result) => !ignore && setStudents(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, version]);

  return (
    <>
      <Section title="학생 포인트" description="학생을 고르면 잔액과 지금 바꿀 수 있는 상품이 바로 보여요.">
        <FormError message={error?.message} details={error?.details} />
        {students === null && !error && <LoadingBlock />}
        {students?.length === 0 && (
          <EmptyState illustration={EmptyRoster} title="수강 중인 학생이 없어요"
            description="학생을 등록하면 출석할 때마다 포인트가 쌓여요."
            action={<Link to={`/stores/${storeId}/students`} className={buttonStyles.primarySmall}>학생 등록하러 가기</Link>} />
        )}
        <ul className="grid gap-1.5 sm:grid-cols-2 lg:grid-cols-3">
          {students?.map((s) => (
            <li key={s.studentId}>
              <button type="button" onClick={() => setSelected(s.studentId)} aria-pressed={selected === s.studentId}
                className={`flex w-full items-center gap-2 rounded-xl px-3 py-2 text-left text-sm ${selected === s.studentId ? 'bg-violet-600/10 ring-1 ring-violet-600' : 'bg-foreground/[0.03] hover:bg-foreground/5'}`}>
                <span className="font-medium">{s.name}</span>
                <span className="text-xs text-muted-foreground">{gradeLabel(s.grade)}</span>
                <span className={`ml-auto tabular-nums font-semibold ${s.balance < 0 ? 'text-destructive' : ''}`}>{s.balance.toLocaleString()}점</span>
              </button>
            </li>
          ))}
        </ul>
      </Section>
      {selected !== null && (
        <StudentPointsDetail key={selected} storeId={storeId} studentId={selected}
          onChanged={() => setVersion((v) => v + 1)} onClose={() => setSelected(null)} />
      )}
    </>
  );
}

function StudentPointsDetail({ storeId, studentId, onChanged, onClose }: {
  storeId: number;
  studentId: number;
  onChanged: () => void;
  onClose: () => void;
}) {
  const handleError = useApiErrorHandler();
  const [prompt, promptDialog] = usePrompt();
  const [confirm, confirmDialog] = useConfirm();
  const [points, setPoints] = useState<StudentPoints | null>(null);
  const [items, setItems] = useState<ExchangeItem[]>([]);
  const [amount, setAmount] = useState('');
  const [memo, setMemo] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    Promise.all([getStudentPoints(storeId, studentId), getExchangeItems(storeId)])
      .then(([p, list]) => {
        if (ignore) return;
        setPoints(p);
        setItems(list.filter((i) => i.available).sort((a, b) => a.price - b.price));
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, studentId, version]);

  const run = async (action: () => Promise<unknown>, done?: string) => {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setVersion((v) => v + 1);
      onChanged();
      if (done) setNotice(done);
      return true;
    } catch (e) {
      setError(handleError(e));
      return false;
    } finally {
      setBusy(false);
    }
  };

  const adjust = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void run(() => adjustPoints(storeId, studentId, { amount: Number(amount), memo: memo.trim() })).then((ok) => {
      if (!ok) return;
      setAmount('');
      setMemo('');
    });
  };

  // 상품 버튼 → 확인 → 기존 교환 API 그대로
  const exchange = async (item: ExchangeItem, studentName: string, balance: number) => {
    const ok = await confirm({
      title: `${studentName} 학생의 포인트로 ${josa(item.name, '을')} 바꿀까요?`,
      description: `${item.price.toLocaleString()}점을 쓰고 쿠폰이 생겨요. 남는 포인트 ${(balance - item.price).toLocaleString()}점`,
      confirmLabel: '바꾸기',
    });
    if (!ok) return;
    let code = '';
    void run(async () => {
      code = (await exchangePoints(storeId, studentId, item.itemId)).code;
    }).then((done) => done && setNotice(`교환했어요. 쿠폰 번호 ${formatCouponCode(code)}`));
  };

  const cancelCoupon = async (couponId: number, name: string) => {
    const reason = await prompt({
      title: `${name} 교환을 취소할까요?`, description: '쿠폰을 취소하고 쓴 포인트를 돌려줘요.',
      label: '사유 (선택)', maxLength: 100, confirmLabel: '교환 취소', danger: true,
    });
    if (reason === null) return;
    void run(() => cancelExchangeCoupon(storeId, studentId, couponId, reason), '포인트를 돌려줬어요.');
  };

  if (!points) {
    return <Section title="포인트"><FormError message={error?.message} details={error?.details} />
      {!error && <LoadingBlock />}</Section>;
  }
  const nearest = nearestProgress(points.progress);
  const goal = nextGoalText(points.nextItem, nearest);
  return (
    <Section title={`${points.name} · ${points.balance.toLocaleString()}점`}
      action={<button type="button" className={buttonStyles.secondary} onClick={onClose}>닫기</button>}>
      {promptDialog}
      {confirmDialog}
      <div className="flex flex-col gap-5">
        {/* 성공은 섹션 맨 위, 오류는 그 아래 (설계 ui-refresh 3.8) */}
        {notice && <StatusNotice key={notice}>{notice}</StatusNotice>}
        <FormError message={error?.message} details={error?.details} />
        {goal && <p className="text-base font-medium" data-testid="next-goal">{goal}</p>}
        <section className="flex flex-col gap-2" aria-labelledby="points-exchange-title">
          <h3 id="points-exchange-title" className="text-sm font-semibold">바꿀 수 있는 상품</h3>
          {items.length === 0 && <p className="text-sm text-muted-foreground">켜진 교환 상품이 없어요.</p>}
          {points.balance < 0 && <p className="text-xs text-destructive">포인트가 0보다 적어 교환할 수 없어요.</p>}
          <ul className="flex flex-wrap gap-2" data-testid="exchange-buttons">
            {items.map((i) => {
              const short = i.price - points.balance;
              return (
                <li key={i.itemId}>
                  <button type="button" disabled={busy || short > 0}
                    className={`${short > 0 ? buttonStyles.secondary : buttonStyles.primarySmall} inline-flex items-center gap-2`}
                    onClick={() => void exchange(i, points.name, points.balance)}>
                    <CouponIcon iconKey={i.iconKey} size="sm" />
                    <span>{i.name} · {i.price.toLocaleString()}점 {short > 0 ? `(${short.toLocaleString()}점 더 필요)` : '바꾸기'}</span>
                  </button>
                </li>
              );
            })}
          </ul>
        </section>
        {points.progress.length > 0 && (
          <ul className="flex flex-wrap gap-2 text-sm" data-testid="point-progress" aria-label="출석 포인트 진행">
            {points.progress.map((p) => (
              <li key={p.ruleId} className="flex items-center gap-1.5 rounded-2xl bg-violet-500/10 px-3 py-1.5">
                <CouponIcon iconKey={p.iconKey} kind="rule" size="sm" />
                <span>{progressText(p)}</span>
                <span className="text-muted-foreground"> (지금 {p.count}번)</span>
              </li>
            ))}
          </ul>
        )}
        <div className="grid gap-4 lg:grid-cols-2">
          <form className="flex flex-wrap content-start items-end gap-2 rounded-2xl border border-border p-3" onSubmit={adjust}>
            <Field id="points-adjust-amount" label="직접 지급(+)·차감(−)">
              <input id="points-adjust-amount" type="number" min={-100000} max={100000} value={amount}
                onChange={(e) => setAmount(e.target.value)} required placeholder="예: 50 또는 -20" className={`${INPUT} w-36 text-foreground`} />
            </Field>
            <Field id="points-adjust-memo" label="사유 (필수)">
              <input id="points-adjust-memo" value={memo} onChange={(e) => setMemo(e.target.value)} maxLength={100}
                required placeholder="예: 발표 칭찬" className={`${INPUT} text-foreground`} />
            </Field>
            <button type="submit" disabled={busy || amount === '' || Number(amount) === 0 || memo.trim() === ''}
              className={buttonStyles.secondary}>반영</button>
          </form>
        </div>

        {points.coupons.length > 0 && (
          <section className="flex flex-col gap-2">
            <h3 className="text-sm font-semibold">교환한 쿠폰</h3>
            <ul className="flex flex-col gap-1.5 text-sm">
              {points.coupons.map((c) => (
                <li key={c.couponId} className="flex flex-wrap items-center gap-2 rounded-2xl bg-foreground/[0.03] px-3 py-2">
                  <span className="flex items-center gap-2 font-medium"><CouponIcon iconKey={c.iconKey} size="sm" /> {c.name}</span>
                  <span className="font-mono text-xs">{formatCouponCode(c.code)}</span>
                  <span className="text-xs text-muted-foreground">{COUPON_STATUS_LABEL[c.status]} · {when(c.issuedAt)}</span>
                  {c.status === 'AVAILABLE' && (
                    <button type="button" disabled={busy} className={`${buttonStyles.danger} ml-auto`}
                      onClick={() => void cancelCoupon(c.couponId, c.name)}>교환 취소</button>
                  )}
                </li>
              ))}
            </ul>
          </section>
        )}

        <section className="flex flex-col gap-2">
          <h3 className="text-sm font-semibold">포인트 내역</h3>
          {points.ledger.length === 0 && <p className="text-sm text-muted-foreground">아직 내역이 없어요.</p>}
          <PointLedgerList ledger={points.ledger} />
        </section>
      </div>
    </Section>
  );
}

/** 포인트 내역: 되돌려진 행은 줄을 긋고, 교환 취소(환불) 행에는 취소 사유를 붙인다 */
export function PointLedgerList({ ledger }: { ledger: LedgerEntry[] }) {
  return (
    <ul className="flex flex-col divide-y divide-border text-sm" data-testid="point-ledger">
      {ledger.map((e) => (
        <li key={e.entryId} className="flex items-center gap-3 py-2">
          <span className="w-24 shrink-0 text-xs text-muted-foreground">{when(e.createdAt)}</span>
          <span className="text-xs text-muted-foreground">{LEDGER_TYPE_LABEL[e.type]}</span>
          <span className={e.reversed ? 'line-through text-muted-foreground' : ''}>
            {e.memo}
            {e.cancelReason && <span className="text-xs text-muted-foreground"> · 사유: {e.cancelReason}</span>}
          </span>
          <span className={`ml-auto tabular-nums font-semibold ${e.amount < 0 ? 'text-destructive' : 'text-emerald-700 dark:text-emerald-300'} ${e.reversed ? 'line-through opacity-60' : ''}`}>
            {signedPoints(e.amount)}
          </span>
        </li>
      ))}
    </ul>
  );
}
