import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 빈 출석부: 학생·담당 반이 없을 때 */
export function EmptyRoster(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <rect x="32" y="16" width="56" height="66" rx="7" className="il-paper" />
      <rect x="46" y="11" width="28" height="11" rx="4" className="il-accent" />
      <rect x="42" y="34" width="8" height="8" rx="2" />
      <path d="M57 38h22" />
      <rect x="42" y="50" width="8" height="8" rx="2" />
      <path d="M57 54h16" />
      <rect x="42" y="66" width="8" height="8" rx="2" className="il-fill" strokeDasharray="3 3" />
      <path d="M57 70h10" strokeDasharray="3 4" />
    </Illustration>
  );
}
