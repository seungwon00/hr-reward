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
import { LEDGER_TYPE_LABEL, signedPoints } from '@/lib/studentPoints';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { usePrompt } from '@/lib/usePrompt';

const when = (value: string) => `${dayLabel(value.slice(0, 10))} ${value.slice(11, 16)}`;

/** 학생별 포인트: 잔액 목록 → 학생을 고르면 진행·내역·직접 지급/차감·교환·교환 쿠폰 */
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
      <Section title="학생 포인트" description="학생을 고르면 포인트 내역과 교환·직접 지급을 할 수 있어요.">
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
  const [points, setPoints] = useState<StudentPoints | null>(null);
  const [items, setItems] = useState<ExchangeItem[]>([]);
  const [amount, setAmount] = useState('');
  const [memo, setMemo] = useState('');
  const [itemId, setItemId] = useState<number | ''>('');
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
        setItems(list.filter((i) => i.available));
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

  const exchange = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (itemId === '') return;
    let code = '';
    void run(async () => {
      code = (await exchangePoints(storeId, studentId, itemId)).code;
    }).then((ok) => ok && setNotice(`교환했어요. 쿠폰 번호 ${formatCouponCode(code)}`));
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
  return (
    <Section title={`${points.name} · ${points.balance.toLocaleString()}점`}
      action={<button type="button" className={buttonStyles.secondary} onClick={onClose}>닫기</button>}>
      {promptDialog}
      <div className="flex flex-col gap-5">
        {/* 성공은 섹션 맨 위, 오류는 그 아래 (설계 ui-refresh 3.8) */}
        {notice && <StatusNotice key={notice}>{notice}</StatusNotice>}
        <FormError message={error?.message} details={error?.details} />
        {points.progress.length > 0 && (
          <ul className="flex flex-wrap gap-2 text-sm" data-testid="point-progress">
            {points.progress.map((p) => (
              <li key={p.ruleId} className="flex items-center gap-1.5 rounded-2xl bg-violet-500/10 px-3 py-1.5">
                <CouponIcon iconKey={p.iconKey} kind="rule" size="sm" />
                <span><span className="font-medium">{p.name}</span>까지</span> <span className="font-semibold">{p.remaining}번</span>
                <span className="text-muted-foreground"> (지금 {p.count}번)</span>
              </li>
            ))}
          </ul>
        )}
        <div className="grid gap-4 lg:grid-cols-2">
          <form className="flex flex-wrap content-start items-end gap-2 rounded-2xl border border-border p-3" onSubmit={exchange}>
            <Field id="points-exchange-item" label="교환">
              <select id="points-exchange-item" value={itemId} required
                onChange={(e) => setItemId(e.target.value === '' ? '' : Number(e.target.value))} className={`${INPUT} text-foreground`}>
                <option value="">상품 고르기</option>
                {items.map((i) => (
                  <option key={i.itemId} value={i.itemId} disabled={i.price > points.balance}>
                    {i.name} ({i.price.toLocaleString()}점)
                  </option>
                ))}
              </select>
            </Field>
            {/* 고른 상품의 아이콘 (select 목록 안에는 그림을 넣을 수 없다) */}
            {itemId !== '' && <CouponIcon iconKey={items.find((i) => i.itemId === itemId)?.iconKey} className="mb-0.5" />}
            <button type="submit" disabled={busy || itemId === ''} className={buttonStyles.primarySmall}>교환</button>
            {points.balance < 0 && <p className="w-full text-xs text-destructive">포인트가 0보다 적어 교환할 수 없어요.</p>}
          </form>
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
