import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 태블릿 등원 완료: 큰 체크와 반짝임 (의미 있는 그림이면 label을 넘긴다) */
export function CheckInSuccess(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <circle cx="60" cy="46" r="30" className="il-accent" stroke="none" />
      <path d="M46 46l10 10 18-20" className="il-line-on-accent" strokeWidth={6} />
      <path d="M20 22l2 6 6 2-6 2-2 6-2-6-6-2 6-2z" className="il-warm" stroke="none" />
      <path d="M98 14l2 5 5 2-5 2-2 5-2-5-5-2 5-2z" className="il-warm" stroke="none" />
      <circle cx="100" cy="62" r="3" className="il-warm" stroke="none" />
      <circle cx="22" cy="66" r="2.5" className="il-fill" stroke="none" />
    </Illustration>
  );
}
