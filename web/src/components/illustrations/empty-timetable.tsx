import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 빈 시간표: 반·수업이 없을 때 */
export function EmptyTimetable(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <rect x="18" y="22" width="64" height="50" rx="6" className="il-fill" />
      <path d="M30 84l8-12M70 84l-8-12" />
      <path d="M30 38h18M30 50h28M30 62h12" strokeDasharray="4 5" />
      <circle cx="88" cy="34" r="16" className="il-paper" />
      <path d="M88 26v8l6 4" className="il-line-accent" />
    </Illustration>
  );
}
