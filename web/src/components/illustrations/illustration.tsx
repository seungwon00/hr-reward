import type { ReactNode } from 'react';

// 직접 그린 일러스트 공통 틀 (설계 docs/design/ui-refresh.md 4장).
// 선은 currentColor(글자색), 면은 index.css의 il-* 클래스(CSS 변수)로 칠한다. 색 값을 직접 쓰지 않는다.
// label이 없으면 장식용(aria-hidden), 있으면 의미 있는 그림(role="img")

export interface IllustrationProps {
  className?: string;
  /** 의미 있는 그림일 때만. 예: 태블릿 "등원 완료" */
  label?: string;
}

export function Illustration({ className, label, children }: IllustrationProps & { children: ReactNode }) {
  const a11y = label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': true };
  return (
    <svg viewBox="0 0 120 96" fill="none" stroke="currentColor" strokeWidth={2.5} strokeLinecap="round"
      strokeLinejoin="round" focusable="false" className={className ?? 'h-24 w-auto text-foreground/70'} {...a11y}>
      {children}
    </svg>
  );
}

/** 그림 아래 그림자 (모든 일러스트 공통) */
export const Ground = () => <ellipse cx="60" cy="88" rx="44" ry="5" className="il-fill" stroke="none" />;
