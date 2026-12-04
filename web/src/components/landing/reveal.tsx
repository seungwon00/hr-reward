import { useEffect, useRef, useState } from 'react';

/**
 * 화면에 들어오면 한 번 살짝 떠오르며 나타난다 (index.css의 .reveal).
 * 움직임 줄이기 설정이면 CSS에서 애니메이션 없이 바로 보인다
 */
export function Reveal({ className = '', delay = 0, children }: {
  className?: string;
  /** ms. 같은 줄의 카드를 순서대로 띄울 때 */
  delay?: number;
  children: React.ReactNode;
}) {
  const ref = useRef<HTMLDivElement>(null);
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) {
        setVisible(true);
        observer.disconnect();
      }
    }, { rootMargin: '0px 0px -10% 0px' });
    observer.observe(el);
    return () => observer.disconnect();
  }, []);

  return (
    <div ref={ref} className={`reveal ${visible ? 'is-visible' : ''} ${className}`}
      style={delay ? { transitionDelay: `${delay}ms` } : undefined}>
      {children}
    </div>
  );
}
