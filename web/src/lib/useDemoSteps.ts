import { useEffect, useRef, useState } from 'react';

/** 움직임 줄이기 설정 (브라우저가 아니면 움직이지 않는 것으로 본다: 서버 렌더·테스트는 마지막 화면) */
export function prefersReducedMotion(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return true;
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/**
 * 랜딩 예시 화면의 단계 넘기기. durations[i]ms 동안 i번째 화면을 보여 주고 끝나면 처음으로 돌아간다.
 * - 화면에 보일 때만 움직인다 (IntersectionObserver)
 * - 움직임 줄이기 설정이면 마지막 단계(완성된 화면)에서 멈춘다
 */
export function useDemoSteps<T extends HTMLElement>(durations: number[]) {
  // 화면 가까이 와서야 그려지는 요소에도 붙도록 콜백 ref로 받는다
  const [el, ref] = useState<T | null>(null);
  const last = durations.length - 1;
  const [reduced] = useState(prefersReducedMotion);
  const [visible, setVisible] = useState(false);
  const [step, setStep] = useState(0);

  useEffect(() => {
    if (reduced || !el || typeof IntersectionObserver === 'undefined') return;
    const observer = new IntersectionObserver(([entry]) => setVisible(entry.isIntersecting), { threshold: 0.3 });
    observer.observe(el);
    return () => observer.disconnect();
  }, [el, reduced]);

  useEffect(() => {
    if (reduced || !visible) return;
    const timer = setTimeout(() => setStep((s) => (s >= last ? 0 : s + 1)), durations[step]);
    return () => clearTimeout(timer);
  }, [durations, last, reduced, step, visible]);

  return { ref, step: reduced ? last : step };
}

/** 화면 가까이 오면 그때 그린다 (첫 화면 밖 예시 화면용). 그 전에는 같은 크기의 빈 틀 */
export function useNearViewport<T extends HTMLElement>(eager: boolean) {
  const ref = useRef<T>(null);
  const [near, setNear] = useState(eager || typeof IntersectionObserver === 'undefined');

  useEffect(() => {
    const el = ref.current;
    if (near || !el) return;
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) {
        setNear(true);
        observer.disconnect();
      }
    }, { rootMargin: '300px 0px' });
    observer.observe(el);
    return () => observer.disconnect();
  }, [near]);

  return { ref, near };
}
