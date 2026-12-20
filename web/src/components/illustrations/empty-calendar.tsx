import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 빈 달력: 근무표·일정이 없을 때 */
export function EmptyCalendar(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <rect x="26" y="20" width="68" height="60" rx="8" className="il-paper" />
      <path d="M26 36h68" />
      <path d="M27 34V28a8 8 0 0 1 8-8h50a8 8 0 0 1 8 8v6z" className="il-accent" stroke="none" />
      <path d="M44 14v12M76 14v12" />
      <g strokeWidth={0} className="il-fill">
        <rect x="36" y="46" width="10" height="8" rx="2" />
        <rect x="55" y="46" width="10" height="8" rx="2" />
        <rect x="74" y="46" width="10" height="8" rx="2" />
        <rect x="36" y="62" width="10" height="8" rx="2" />
        <rect x="55" y="62" width="10" height="8" rx="2" />
      </g>
      <path d="M74 62l10 8M84 62l-10 8" className="il-line-accent" />
    </Illustration>
  );
}
