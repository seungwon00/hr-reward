import { useEffect, useState } from 'react';
import { Gift, X } from 'lucide-react';
import { Dialog } from 'radix-ui';
import { getMyCoupons, type Coupon, type MyCouponTab } from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import { CouponStatusBadge } from '@/components/coupon/coupon-shared';
import { Panel } from '@/components/ui/app-shell';
import { FormError } from '@/components/ui/auth-shared';
import { endedLabel, formatCouponCode, isExpiringSoon, remainingLabel } from '@/lib/coupon';
import { dayLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

const TABS: { key: MyCouponTab; label: string }[] = [
  { key: 'AVAILABLE', label: '사용 가능' },
  { key: 'USED', label: '사용 완료' },
  { key: 'EXPIRED', label: '만료' },
];

/**
 * 내 쿠폰함: 사용 가능(만료 가까운 순) / 사용 완료 / 만료(지급 취소 포함, 사유 표시).
 * 카드를 누르면 매장에서 보여 줄 코드를 크게 띄운다 (나중에 같은 코드로 QR)
 */
export function MyCoupons({ storeId, extraTabs }: { storeId: number; extraTabs?: React.ReactNode }) {
  const handleError = useApiErrorHandler();
  const [tab, setTab] = useState<MyCouponTab>('AVAILABLE');
  const [coupons, setCoupons] = useState<Coupon[] | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);
  const [opened, setOpened] = useState<Coupon | null>(null);

  useEffect(() => {
    let ignore = false;
    getMyCoupons(storeId, tab)
      .then((r) => !ignore && setCoupons(r))
      .catch((e: unknown) => {
        if (ignore) return;
        setError(handleError(e));
        setCoupons([]);
      });
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, tab]);

  const tabs = (
    <div className="flex flex-wrap items-center gap-2">
      {extraTabs}
      <div role="tablist" aria-label="쿠폰 상태" className="flex gap-1 rounded-2xl bg-foreground/5 p-1">
        {TABS.map(({ key, label }) => (
          <button key={key} type="button" role="tab" aria-selected={tab === key}
            onClick={() => { setCoupons(null); setTab(key); }}
            className={`rounded-xl px-4 py-1.5 text-sm font-medium transition-colors ${
              tab === key ? 'bg-background shadow-sm' : 'text-muted-foreground hover:text-foreground'
            }`}>
            {label}
          </button>
        ))}
      </div>
    </div>
  );

  return (
    <Panel title="내 쿠폰" action={tabs}>
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        {coupons === null && <p className="text-sm text-muted-foreground">불러오는 중...</p>}
        {coupons?.length === 0 && (
          <p className="text-sm text-muted-foreground">
            {tab === 'AVAILABLE' ? '사용할 수 있는 쿠폰이 없어요.' : '쿠폰이 없어요.'}
          </p>
        )}
        {coupons && coupons.length > 0 && (
          <ul className="grid gap-3 sm:grid-cols-2">
            {coupons.map((c) => (
              <li key={c.couponId}>
                <button type="button" data-testid="my-coupon" onClick={() => setOpened(c)}
                  className={`flex w-full flex-col gap-2 rounded-2xl border p-4 text-left transition-colors hover:bg-foreground/5 ${
                    c.status === 'AVAILABLE' ? 'border-violet-300 dark:border-violet-800' : 'border-border opacity-70'
                  }`}>
                  <div className="flex items-start justify-between gap-2">
                    <span className="flex items-center gap-2 font-semibold"><Gift className="h-4 w-4 text-violet-500" /> {c.name}</span>
                    {c.status === 'AVAILABLE' && c.daysLeft !== null ? (
                      <span className={`shrink-0 rounded-full px-2 py-0.5 text-xs font-medium ${
                        isExpiringSoon(c) ? 'bg-amber-500/15 text-amber-700 dark:text-amber-400' : 'bg-violet-500/10 text-violet-700 dark:text-violet-300'
                      }`}>
                        {remainingLabel(c.daysLeft)}
                      </span>
                    ) : <CouponStatusBadge status={c.status} />}
                  </div>
                  {c.reason && <p className="text-sm">“{c.reason}”</p>}
                  <p className="text-xs text-muted-foreground">
                    {dayLabel(c.issuedAt.slice(0, 10))} · {c.issuedByName} 지급 · {c.status === 'AVAILABLE' ? `${dayLabel(c.lastValidDate)}까지` : endedLabel(c)}
                  </p>
                </button>
              </li>
            ))}
          </ul>
        )}
      </div>
      <CouponDetail coupon={opened} onClose={() => setOpened(null)} />
    </Panel>
  );
}

// 매장에서 보여 줄 쿠폰 코드. 사용 가능할 때만 코드를 크게 보여 준다
function CouponDetail({ coupon, onClose }: { coupon: Coupon | null; onClose: () => void }) {
  return (
    <Dialog.Root open={coupon !== null} onOpenChange={(open) => !open && onClose()}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-40 bg-black/40" />
        <Dialog.Content className="fixed left-1/2 top-1/2 z-50 flex w-[calc(100vw-2rem)] max-w-md -translate-x-1/2 -translate-y-1/2 flex-col gap-4 rounded-3xl border border-border bg-popover p-6 text-popover-foreground shadow-xl">
          {coupon && (
            <>
              <div className="flex items-start justify-between gap-3">
                <div>
                  <Dialog.Title className="text-lg font-semibold">{coupon.name}</Dialog.Title>
                  <Dialog.Description className="text-sm text-muted-foreground">
                    {coupon.description ?? '매장에서 직원에게 이 화면을 보여 주세요.'}
                  </Dialog.Description>
                </div>
                <Dialog.Close aria-label="닫기" className="rounded-full p-1 hover:bg-foreground/5"><X className="h-5 w-5" /></Dialog.Close>
              </div>

              {coupon.status === 'AVAILABLE' ? (
                <div className="flex flex-col items-center gap-2 rounded-2xl bg-violet-500/10 px-4 py-6">
                  <span className="text-xs font-medium text-violet-700 dark:text-violet-300">쿠폰 코드</span>
                  {/* 매장 관리자가 읽거나 입력하기 쉽게 크게, 5자씩. 나중에 이 자리에 QR */}
                  <span data-testid="coupon-code" className="select-all font-mono text-4xl font-bold tracking-widest tabular-nums sm:text-5xl">
                    {formatCouponCode(coupon.code)}
                  </span>
                  <span className="text-sm">
                    {coupon.daysLeft !== null && remainingLabel(coupon.daysLeft)} · {dayLabel(coupon.lastValidDate)}까지
                  </span>
                </div>
              ) : (
                <div className="flex items-center gap-2 rounded-2xl bg-foreground/5 px-4 py-4 text-sm">
                  <CouponStatusBadge status={coupon.status} /> {endedLabel(coupon)}
                </div>
              )}

              <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
                <dt className="text-muted-foreground">지급</dt>
                <dd>{dayLabel(coupon.issuedAt.slice(0, 10))} · {coupon.issuedByName}</dd>
                {coupon.reason && (<><dt className="text-muted-foreground">사유</dt><dd>{coupon.reason}</dd></>)}
              </dl>
            </>
          )}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
