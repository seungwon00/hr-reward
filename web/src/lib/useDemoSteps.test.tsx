// @vitest-environment jsdom
import { act } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useDemoSteps, useNearViewport } from '@/lib/useDemoSteps';
import { cleanup, render } from '@/test/dom';

// 화면에 보일 때만 움직이고, 움직임 줄이기면 마지막 화면에서 멈춘다
let observers: { cb: IntersectionObserverCallback; el: Element | null }[] = [];
class FakeObserver {
  cb: IntersectionObserverCallback;
  constructor(cb: IntersectionObserverCallback) {
    this.cb = cb;
    observers.push({ cb, el: null });
  }
  observe(el: Element) { observers[observers.length - 1].el = el; }
  disconnect() {}
}
const setVisible = (visible: boolean) => act(() => {
  for (const o of observers) o.cb([{ isIntersecting: visible } as IntersectionObserverEntry], {} as IntersectionObserver);
});
const motion = (reduce: boolean) =>
  vi.stubGlobal('matchMedia', (q: string) => ({ matches: reduce && q.includes('reduce'), media: q }));

function Demo() {
  const { ref, step } = useDemoSteps<HTMLDivElement>(STEPS);
  return <div ref={ref} data-testid="step">{step}</div>;
}
const STEPS = [100, 100, 100];
const step = () => document.querySelector('[data-testid="step"]')!.textContent;

beforeEach(() => {
  observers = [];
  vi.useFakeTimers();
  vi.stubGlobal('IntersectionObserver', FakeObserver);
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('useDemoSteps (jsdom)', () => {
  it('보일 때만 단계를 넘기고 끝나면 처음으로', async () => {
    motion(false);
    await render(<Demo />);
    expect(step()).toBe('0');
    act(() => { vi.advanceTimersByTime(500); });
    expect(step()).toBe('0'); // 아직 화면 밖

    setVisible(true);
    act(() => { vi.advanceTimersByTime(100); });
    expect(step()).toBe('1');
    act(() => { vi.advanceTimersByTime(100); });
    act(() => { vi.advanceTimersByTime(100); });
    expect(step()).toBe('0');

    setVisible(false);
    act(() => { vi.advanceTimersByTime(1000); });
    expect(step()).toBe('0');
  });

  it('움직임 줄이기면 마지막 화면에서 멈춘다', async () => {
    motion(true);
    await render(<Demo />);
    setVisible(true);
    act(() => { vi.advanceTimersByTime(1000); });
    expect(step()).toBe('2');
  });
});

describe('useNearViewport (jsdom)', () => {
  function Lazy() {
    const { ref, near } = useNearViewport<HTMLDivElement>(false);
    return <div ref={ref} data-testid="lazy">{near ? 'drawn' : ''}</div>;
  }

  it('화면 가까이 오기 전에는 그리지 않는다', async () => {
    await render(<Lazy />);
    expect(document.querySelector('[data-testid="lazy"]')!.textContent).toBe('');
    setVisible(true);
    expect(document.querySelector('[data-testid="lazy"]')!.textContent).toBe('drawn');
  });
});
