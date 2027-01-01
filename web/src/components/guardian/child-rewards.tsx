import { useEffect, useState } from 'react';
import type { ChildCoupon, ChildPoints } from '@/api/guardian';
import type { ErrorView } from '@/api/errorMessage';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { COUPON_STATUS_LABEL } from '@/lib/coupon';
import { monthDay, monthDayTime } from '@/lib/guardian';
import { LEDGER_TYPE_LABEL, nearestProgress, nextGoalText, progressText, signedPoints } from '@/lib/studentPoints';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 학생 포인트(잔액·다음 목표 교환 상품·출석 포인트 진행·최근 내역)와 쿠폰 (보호자·학생 본인, 그 학생이 받은 것만).
// loadPoints·loadCoupons: 보호자는 자녀 API, 학생은 /me/student API (본문이 같다). 바뀌면 다시 불러오므로 고정된 함수를 넘긴다
export function ChildRewards({ loadPoints, loadCoupons }: {
  loadPoints: () => Promise<ChildPoints>;
  loadCoupons: () => Promise<ChildCoupon[]>;
}) {
  const handleError = useApiErrorHandler();
  const [points, setPoints] = useState<ChildPoints | null>(null);
  const [coupons, setCoupons] = useState<ChildCoupon[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    Promise.all([loadPoints(), loadCoupons()])
      .then(([p, c]) => {
        if (ignore) return;
        setPoints(p);
        setCoupons(c);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, loadCoupons, loadPoints]);

  if (!points || !coupons) {
    return <Section title="포인트"><FormError message={error?.message} details={error?.details} />{!error && <LoadingBlock />}</Section>;
  }

  const goal = nextGoalText(points.nextItem, nearestProgress(points.progress));
  return (
    <>
      <Section title="포인트">
        <div className="flex flex-col gap-4" data-testid="child-points">
          <p className="text-3xl font-semibold tabular-nums">{points.balance.toLocaleString()}<span className="ml-1 text-base font-normal">점</span></p>
          {goal && <p className="font-medium" data-testid="child-next-goal">{goal}</p>}
          {points.progress.length > 0 && (
            <ul className="flex flex-col gap-1.5 text-sm" aria-label="출석 포인트 진행">
              {points.progress.map((p) => (
                <li key={p.ruleId} data-testid="child-progress" className="rounded-2xl bg-foreground/5 px-3 py-2">
                  {progressText(p)}
                </li>
              ))}
            </ul>
          )}
          <div className="flex flex-col gap-1.5">
            <h3 className="text-sm font-semibold">최근 내역</h3>
            {points.ledger.length === 0 && <p className="text-sm text-muted-foreground">아직 내역이 없어요.</p>}
            <ul className="flex flex-col gap-1 text-sm">
              {points.ledger.map((e, i) => (
                <li key={`${e.createdAt}-${i}`} data-testid="child-ledger" className="flex flex-wrap items-center gap-x-2">
                  <span className={`tabular-nums font-medium ${e.reversed ? 'line-through text-muted-foreground' : ''}`}>{signedPoints(e.amount)}</span>
                  <span>{LEDGER_TYPE_LABEL[e.type]}{e.memo && ` · ${e.memo}`}</span>
                  <span className="ml-auto text-xs text-muted-foreground">{monthDayTime(e.createdAt)}</span>
                </li>
              ))}
            </ul>
          </div>
        </div>
      </Section>
      <Section title="쿠폰">
        {coupons.length === 0 && <p className="text-sm text-muted-foreground">받은 쿠폰이 없어요.</p>}
        <ul className="flex flex-col gap-2 text-sm" data-testid="child-coupons">
          {coupons.map((c) => (
            <li key={c.couponId} data-testid="child-coupon" className="flex flex-wrap items-center gap-x-3 gap-y-1 rounded-2xl border border-border px-3 py-2">
              <span className="font-medium">{c.name}</span>
              <span className="font-mono tracking-wider">{c.code}</span>
              <span className="text-xs text-muted-foreground">{COUPON_STATUS_LABEL[c.status]}</span>
              {c.status === 'AVAILABLE' && <span className="ml-auto text-xs text-muted-foreground">{monthDay(c.lastValidDate)}까지</span>}
            </li>
          ))}
        </ul>
      </Section>
    </>
  );
}
