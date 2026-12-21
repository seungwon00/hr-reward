import { useEffect, useState } from 'react';

/** 화면 폭 조건이 맞는지. matchMedia가 없으면(테스트·서버 렌더) fallback */
export function useMediaQuery(query: string, fallback = false): boolean {
  const supported = typeof window !== 'undefined' && typeof window.matchMedia === 'function';
  const [matches, setMatches] = useState(() => (supported ? window.matchMedia(query).matches : fallback));
  useEffect(() => {
    if (!supported) return;
    const mq = window.matchMedia(query);
    const update = () => setMatches(mq.matches);
    update();
    mq.addEventListener('change', update);
    return () => mq.removeEventListener('change', update);
  }, [query, supported]);
  return matches;
}

/** Tailwind lg(1024px) 이상 */
export const DESKTOP_QUERY = '(min-width: 64rem)';
