import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 빈 일터: 소속된 매장·학원이 없을 때 */
export function EmptyWorkplace(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <rect x="28" y="40" width="64" height="44" rx="3" className="il-paper" />
      <path d="M24 40l6-18h60l6 18z" className="il-accent" />
      <path d="M40 22l-4 18M52 22l-2 18M68 22l2 18M80 22l4 18" className="il-line-on-accent" strokeWidth={2} />
      <path d="M24 40a6 6 0 0 0 12 0 6 6 0 0 0 12 0 6 6 0 0 0 12 0 6 6 0 0 0 12 0 6 6 0 0 0 12 0 6 6 0 0 0 12 0" className="il-paper" />
      <rect x="38" y="56" width="18" height="28" rx="2" className="il-fill" />
      <rect x="64" y="56" width="18" height="14" rx="2" className="il-fill" />
      <circle cx="51" cy="71" r="1.5" fill="currentColor" stroke="none" />
    </Illustration>
  );
}
