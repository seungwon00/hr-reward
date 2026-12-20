// @vitest-environment jsdom
import { act } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import LandingPage from '@/pages/LandingPage';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

let root: Root | null = null;
// 첫 화면의 Reveal(스크롤 등장)이 쓰는 IntersectionObserver (jsdom에는 없다)
beforeEach(() => vi.stubGlobal('IntersectionObserver', class { observe() {} disconnect() {} }));
afterEach(() => {
  act(() => root?.unmount());
  document.body.innerHTML = '';
  vi.unstubAllGlobals();
});

function Where() {
  const { pathname, search, hash } = useLocation();
  return <p data-testid="where">{pathname + search + hash}</p>;
}

async function open(path: string) {
  const host = document.body.appendChild(document.createElement('div'));
  root = createRoot(host);
  await act(async () => root!.render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/store" element={<Where />} />
        <Route path="/academy" element={<Where />} />
      </Routes>
    </MemoryRouter>,
  ));
  return document.querySelector('[data-testid="where"]')?.textContent ?? null;
}

describe('예전 주소 /?for= → 업종별 랜딩 (jsdom)', () => {
  it('?for=academy → /academy, ?for=store → /store (해시는 그대로)', async () => {
    expect(await open('/?for=academy')).toBe('/academy');
    act(() => root!.unmount());
    expect(await open('/?for=store#faq')).toBe('/store#faq');
  });

  it('?for가 없거나 모르는 값이면 첫 화면 그대로', async () => {
    expect(await open('/')).toBeNull();
    expect(document.body.textContent).toContain('매장이에요');
  });
});
