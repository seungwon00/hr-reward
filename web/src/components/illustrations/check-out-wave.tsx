import { Ground, Illustration, type IllustrationProps } from '@/components/illustrations/illustration';

/** 태블릿 하원: 손 흔들기 (의미 있는 그림이면 label을 넘긴다) */
export function CheckOutWave(props: IllustrationProps) {
  return (
    <Illustration {...props}>
      <Ground />
      <g transform="rotate(-12 60 50)">
        <path d="M44 48V30a5 5 0 0 1 10 0v14V22a5 5 0 0 1 10 0v22V26a5 5 0 0 1 10 0v24l3-8a5 5 0 0 1 9 4l-7 20a20 20 0 0 1-19 14h-2a16 16 0 0 1-16-16z" className="il-paper" />
        <path d="M44 48a5 5 0 0 0-10 0v6" />
      </g>
      <path d="M22 30a20 20 0 0 1 6-12M16 40a30 30 0 0 1 8-26" className="il-line-accent" />
      <path d="M98 30a20 20 0 0 0-6-12M104 40a30 30 0 0 0-8-26" className="il-line-accent" />
    </Illustration>
  );
}
