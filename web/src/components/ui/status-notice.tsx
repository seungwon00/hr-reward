import { useEffect, useState, type ReactNode } from 'react';

const FADE_MS = 5000;

/**
 * 동작 성공 메시지 (설계 ui-refresh 3.8): 누른 섹션 맨 위 role="status". 5초 뒤 흐려지지만 내용은 남는다.
 * 내용이 바뀌면(key) 다시 진하게 시작한다
 */
export function StatusNotice({ children }: { children: ReactNode }) {
  const [faded, setFaded] = useState(false);
  useEffect(() => {
    const timer = setTimeout(() => setFaded(true), FADE_MS);
    return () => clearTimeout(timer);
  }, []);
  return (
    <p role="status" data-testid="status-notice"
      className={`rounded-2xl bg-accent-soft px-4 py-3 text-sm transition-opacity duration-500 ${faded ? 'opacity-60' : ''}`}>
      {children}
    </p>
  );
}
