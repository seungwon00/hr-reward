import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 빈 영수증: 명세서·급여 기록이 없을 때 */
export function EmptyReceipt(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <path d="M36 14h48v66l-6-4-6 4-6-4-6 4-6-4-6 4-6-4-6 4z" className="il-paper" />
      <path d="M46 28h28M46 38h20M46 48h24" />
      <path d="M46 62h28" className="il-line-accent" strokeWidth={3.5} />
      <circle cx="86" cy="24" r="10" className="il-accent" stroke="none" />
      <path d="M82 24h8" className="il-line-on-accent" />
    </Illustration>
  );
}
