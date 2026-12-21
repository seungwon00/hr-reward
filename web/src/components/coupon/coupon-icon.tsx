import { iconFor, type IconKind } from '@/lib/couponIcons';

const SIZE = {
  sm: { box: 'h-6 w-6', icon: 'h-3.5 w-3.5' },
  md: { box: 'h-9 w-9', icon: 'h-5 w-5' },
  lg: { box: 'h-12 w-12', icon: 'h-6 w-6' },
} as const;

/**
 * 쿠폰 종류·보상 규칙 아이콘: 둥근 색 칩 안의 선 아이콘. 장식용이라 aria-hidden (옆의 이름 글자가 뜻을 전한다).
 * 키가 없거나 모르는 키면 기본 아이콘 (쿠폰은 Ticket, 보상 규칙은 Star)
 */
export function CouponIcon({ iconKey, kind = 'coupon', size = 'md', className = '' }: {
  iconKey: string | null | undefined;
  kind?: IconKind;
  size?: keyof typeof SIZE;
  className?: string;
}) {
  const { key, Icon, chip } = iconFor(iconKey, kind);
  return (
    <span aria-hidden="true" data-coupon-icon={key || `default-${kind}`}
      className={`inline-flex shrink-0 items-center justify-center rounded-full ${chip} ${SIZE[size].box} ${className}`}>
      <Icon className={SIZE[size].icon} strokeWidth={1.75} />
    </span>
  );
}
