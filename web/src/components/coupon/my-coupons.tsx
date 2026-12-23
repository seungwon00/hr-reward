import { useEffect, useState } from 'react';
import { ChevronDown, X } from 'lucide-react';
import { Dialog } from 'radix-ui';
import { getMyCoupons, type Coupon, type MyCouponTab } from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { CouponStatusBadge } from '@/components/coupon/coupon-shared';
import { EmptyCouponBox } from '@/components/illustrations/empty-coupon-box';
import { FormError } from '@/components/ui/auth-shared';
import { EmptyState } from '@/components/ui/empty-state';
import { PageTabs } from '@/components/ui/page-tabs';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import {
  endedLabel, formatCouponCode, groupCoupons, isExpiringSoon, remainingLabel, type CouponGroup,
} from '@/lib/coupon';
import { dayLabel } from '@/lib/schedule';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useOrgTerms } from '@/lib/useOrgTerms';

const TABS: { key: MyCouponTab; label: string }[] = [
  { key: 'AVAILABLE', label: '사용 가능' },
  { key: 'USED', label: '사용 완료' },
  { key: 'EXPIRED', label: '만료' },
];

/**
 * 내 쿠폰함: 사용 가능(만료 가까운 순) / 사용 완료 / 만료(지급 취소 포함, 사유 표시).
 * 같은 종류·만료일·사유는 "음료 1잔 무료 × 3"으로 묶고, 누르면 펼쳐 장마다 코드를 본다.
 * 한 장을 누르면 매장에서 보여 줄 코드를 크게 띄운다 (나중에 같은 코드로 QR)
 */
export function MyCoupons({ storeId, extraTabs }: { storeId: number; extraTabs?: React.ReactNode }) {
  const handleError = useApiErrorHandler();
  const terms = useOrgTerms();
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

  const select = (key: MyCouponTab) => {
    if (key === tab) return;
    setCoupons(null);
    setTab(key);
  };

  // 탭 상태는 주소에 남기지 않는다: 매니저 쿠폰 화면 안(내 쿠폰 탭)에서도 쓰여 그 화면의 탭과 겹치지 않게
  return (
    <Section title="받은 쿠폰" action={extraTabs}>
      <PageTabs label="쿠폰 상태" tabs={TABS} current={tab} onSelect={select}>
        <FormError message={error?.message} details={error?.details} />
        {coupons === null && <LoadingBlock lines={2} />}
        {coupons?.length === 0 && (tab === 'AVAILABLE' ? (
          <EmptyState illustration={EmptyCouponBox} title="사용할 수 있는 쿠폰이 없어요"
            description={`${terms.org}에서 쿠폰을 받으면 여기에 모여요. 받은 쿠폰은 ${terms.org}에서 코드를 보여 주고 써요.`} />
        ) : (
          // 상태 탭으로 거른 결과가 없을 때는 그림 없이 한 줄 (설계 3.6)
          <p className="text-sm text-muted-foreground">{tab === 'USED' ? '사용한 쿠폰이 없어요.' : '만료된 쿠폰이 없어요.'}</p>
        ))}
        {coupons && coupons.length > 0 && (
          <ul className="grid items-start gap-3 sm:grid-cols-2">
            {groupCoupons(coupons).map((g) => (
              <li key={g.key} className="min-w-0">
                <CouponGroupCard group={g} onOpen={setOpened} />
              </li>
            ))}
          </ul>
        )}
      </PageTabs>
      <CouponDetail coupon={opened} onClose={() => setOpened(null)} />
    </Section>
  );
}

/**
 * 쿠폰 카드. 1장이면 누르면 바로 코드 크게 보기, 여러 장이면 펼쳐서 장마다 코드를 보여 준다.
 * 1장 = 1회 사용이라 사용하면 사용 가능 묶음의 장수가 줄어든다. 랜딩 미리보기도 예시 데이터로 이 카드를 쓴다
 */
export function CouponGroupCard({ group, onOpen }: { group: CouponGroup; onOpen: (coupon: Coupon) => void }) {
  const [expanded, setExpanded] = useState(false);
  const first = group.coupons[0];
  const count = group.coupons.length;
  const available = first.status === 'AVAILABLE';

  return (
    <div className={`flex flex-col rounded-2xl border ${available ? 'border-violet-300 dark:border-violet-800' : 'border-border opacity-70'}`}>
      <button type="button" data-testid="my-coupon" aria-expanded={count > 1 ? expanded : undefined}
        onClick={() => (count > 1 ? setExpanded(!expanded) : onOpen(first))}
        className="flex w-full items-start gap-3 rounded-2xl p-4 text-left transition-colors hover:bg-foreground/5">
        {/* 카드 왼쪽 큰 아이콘 (쿠폰 종류의 지금 아이콘) */}
        <CouponIcon iconKey={first.iconKey} size="lg" />
        <div className="flex min-w-0 flex-1 flex-col gap-2">
          <div className="flex items-start justify-between gap-2">
            <span className="flex min-w-0 items-center gap-2 break-words font-semibold">
              {first.name}
              {count > 1 && <span data-testid="coupon-count-in-group" className="tabular-nums text-violet-600">× {count}</span>}
            </span>
            {available && first.daysLeft !== null ? (
              <span className={`shrink-0 rounded-full px-2 py-0.5 text-xs font-medium ${
                isExpiringSoon(first) ? 'bg-amber-500/15 text-amber-700 dark:text-amber-400' : 'bg-violet-500/10 text-violet-700 dark:text-violet-300'
              }`}>
                {remainingLabel(first.daysLeft)}
              </span>
            ) : <CouponStatusBadge status={first.status} />}
          </div>
          {first.reason && <p className="text-sm">“{first.reason}”</p>}
          <p className="flex items-center justify-between gap-2 text-xs text-muted-foreground">
            <span>
              {dayLabel(first.issuedAt.slice(0, 10))} · {first.issuedByName} 지급 · {available ? `${dayLabel(first.lastValidDate)}까지` : endedLabel(first)}
            </span>
            {count > 1 && (
              <span className="flex shrink-0 items-center gap-0.5 font-medium text-violet-600">
                {available ? `남은 ${count}장` : `${count}장`}
                <ChevronDown className={`h-3.5 w-3.5 transition-transform ${expanded ? 'rotate-180' : ''}`} />
              </span>
            )}
          </p>
        </div>
      </button>
      {count > 1 && expanded && (
        <ul className="flex flex-col divide-y divide-border border-t border-border px-4">
          {group.coupons.map((c, i) => (
            <li key={c.couponId} className="flex items-center justify-between gap-3 py-2 text-sm">
              <span className="text-muted-foreground">{i + 1}장째</span>
              <span className="font-mono tracking-wider">{formatCouponCode(c.code)}</span>
              <button type="button" onClick={() => onOpen(c)} className="text-xs font-medium text-violet-600 hover:underline">
                {available ? '코드 크게 보기' : '자세히'}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

// 매장에서 보여 줄 쿠폰 코드. 사용 가능할 때만 코드를 크게 보여 준다
function CouponDetail({ coupon, onClose }: { coupon: Coupon | null; onClose: () => void }) {
  const terms = useOrgTerms();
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
                    {coupon.description ?? `${terms.org}에서 이 화면을 보여 주세요.`}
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
