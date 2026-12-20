import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 빈 쿠폰함: 쿠폰이 없을 때 */
export function EmptyCouponBox(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <path d="M44 46l6-24h28l-4 24" className="il-paper" />
      <circle cx="62" cy="33" r="3" className="il-accent" stroke="none" />
      <path d="M58 40h12" className="il-line-accent" />
      <path d="M26 46h68l-6 34H32z" className="il-fill" />
      <path d="M26 46l-6-10h34l6 10M94 46l6-10H66l-6 10" className="il-paper" />
      <path d="M50 62h20" />
    </Illustration>
  );
}
