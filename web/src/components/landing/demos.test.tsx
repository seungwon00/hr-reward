// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MiniClosingDemo, StorePayslipDemo, StoreScheduleDemo } from '@/components/landing/demos';
import { cleanup, render } from '@/test/dom';

// 예시 화면 틀(Device): 표형 예시는 좁은 화면에서 줄이지 않고 앞쪽만 원래 크기로 보여 준다
const screen = (narrow: boolean) => vi.stubGlobal('matchMedia', (q: string) => ({
  matches: narrow && q.includes('max-width'),
  media: q,
  addEventListener: () => {},
  removeEventListener: () => {},
}));
// jsdom에는 레이아웃이 없어서 자리 너비(clientWidth)를 정해 준다
class FakeResizeObserver {
  cb: () => void;
  constructor(cb: () => void) { this.cb = cb; }
  observe() { this.cb(); }
  disconnect() {}
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

const setup = (narrow: boolean, boxWidth: number) => {
  screen(narrow);
  vi.stubGlobal('ResizeObserver', FakeResizeObserver);
  vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(boxWidth);
};
const device = () => document.querySelector<HTMLElement>('[data-device]')!;
const clip = () => device().parentElement!;

describe('표형 예시 화면 (근무표·시간표·근태 마감)', () => {
  it('md 미만: 통째로 줄이지 않고(원래 글씨 크기) 앞쪽만 보여 주며 오른쪽 끝을 흐리게', async () => {
    setup(true, 320);
    await render(<StoreScheduleDemo eager />);
    expect(device().style.transform).toBe('');
    expect(clip().className).toContain('fade-right');
    expect(clip().dataset.cropped).toBe('true');
    // 보여 주는 너비는 앞쪽 3열 정도로 좁힌다 (자리 전체가 아니라)
    expect(parseInt(clip().parentElement!.style.maxWidth)).toBeLessThan(320);
  });

  it('근태 마감 표도 같은 규칙', async () => {
    setup(true, 300);
    await render(<MiniClosingDemo />);
    expect(clip().className).toContain('fade-right');
    expect(device().style.transform).toBe('');
  });

  it('md 이상: 자르지 않고 자리에 맞춰 통째로 줄인다', async () => {
    setup(false, 272);
    await render(<StoreScheduleDemo eager />);
    expect(clip().className).not.toContain('fade-right');
    expect(device().style.transform).toBe('scale(0.5)');
  });

  it('표가 아닌 예시(휴대폰)는 좁은 화면에서도 자르지 않는다', async () => {
    setup(true, 182);
    await render(<StorePayslipDemo eager />);
    expect(clip().className).not.toContain('fade-right');
    expect(device().style.transform).toBe('scale(0.75)');
  });
});

describe('태블릿 크기 예시 화면 높이', () => {
  it('휴대폰과 같은 규칙: 높이를 내용에 맞춘다 (근무표 아래 빈 공간 없음)', async () => {
    setup(false, 542);
    vi.spyOn(HTMLElement.prototype, 'offsetHeight', 'get').mockReturnValue(180);
    await render(<StoreScheduleDemo eager />);
    expect(device().dataset.device).toBe('tablet');
    expect(device().style.height).toBe('180px');
  });
});
