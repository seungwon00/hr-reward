import { Info } from 'lucide-react';
import type { CouponStatus } from '@/api/coupon';
import { COUPON_STATUS_LABEL } from '@/lib/coupon';
import { useOrgTerms } from '@/lib/useOrgTerms';

export const INPUT =
  'rounded-2xl border border-border bg-foreground/5 px-3 py-2.5 text-sm focus:border-violet-400/70 focus:outline-none';

const STATUS_STYLE: Record<CouponStatus, string> = {
  AVAILABLE: 'bg-violet-500/10 text-violet-700 dark:text-violet-300',
  USED: 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-400',
  EXPIRED: 'bg-foreground/5 text-muted-foreground',
  CANCELLED: 'bg-destructive/10 text-destructive',
};

export const CouponStatusBadge = ({ status }: { status: CouponStatus }) => (
  <span className={`rounded-full px-2 py-0.5 text-xs font-medium ${STATUS_STYLE[status]}`}>{COUPON_STATUS_LABEL[status]}</span>
);

/** 쿠폰 종류 만들기·지급 화면 공통 안내: 매장 혜택 전용, 퇴사 시 자동 취소 */
export function CouponPolicyNotice() {
  const terms = useOrgTerms();
  return (
    <p className="flex items-start gap-2 rounded-2xl bg-foreground/5 px-4 py-3 text-sm text-muted-foreground">
      <Info className="mt-0.5 h-4 w-4 shrink-0" />
      <span>
        쿠폰은 음료·식사 같은 <strong className="font-medium text-foreground">{terms.org} 혜택</strong>용이에요. 현금성 보너스는 급여로 지급해 주세요.
        <br />퇴사 시 미사용 쿠폰은 자동 취소돼요.
      </span>
    </p>
  );
}
