import { act, type ReactElement } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { MemoryRouter } from 'react-router';

// jsdom 테스트용 (파일 상단에 `// @vitest-environment jsdom`): 실제 DOM에 그려 다이얼로그를 열고 누른다

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

let root: Root | null = null;
let host: HTMLElement | null = null;

/** 라우터 안에 그린다 (path: 시작 주소). 다음 render 전이나 cleanup에서 지운다 */
export async function render(element: ReactElement, { path = '/' }: { path?: string } = {}) {
  cleanup();
  host = document.createElement('div');
  document.body.appendChild(host);
  root = createRoot(host);
  await act(async () => root!.render(<MemoryRouter initialEntries={[path]}>{element}</MemoryRouter>));
}

export function cleanup() {
  if (root) act(() => root!.unmount());
  host?.remove();
  root = null;
  host = null;
  document.body.innerHTML = '';
}

/** 조건이 맞을 때까지 기다린다 (비동기 불러오기·상태 변경) */
export async function waitFor<T>(find: () => T | null | undefined | false, timeoutMs = 1000): Promise<T> {
  const start = Date.now();
  for (;;) {
    const found = find();
    if (found) return found;
    if (Date.now() - start > timeoutMs) throw new Error('waitFor: 시간 초과');
    await act(async () => { await new Promise((r) => setTimeout(r, 10)); });
  }
}

const textOf = (el: Element) => (el.textContent ?? '').replace(/\s+/g, ' ').trim();

/** 글자가 정확히 같은 버튼 (scope 안에서, 기본은 문서 전체) */
export const button = (name: string, scope: ParentNode = document) =>
  [...scope.querySelectorAll('button')].find((b) => textOf(b) === name) ?? null;

/** 열린 확인 다이얼로그 */
export const dialog = () => document.querySelector<HTMLElement>('[role="alertdialog"]');

export async function click(el: Element) {
  await act(async () => { (el as HTMLElement).click(); });
}

/** 입력칸에 글자를 넣는다 (React가 바뀐 값을 알아채도록 기본 setter + input 이벤트) */
export async function type(el: HTMLTextAreaElement | HTMLInputElement, text: string) {
  const setter = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(el), 'value')!.set!;
  await act(async () => {
    setter.call(el, text);
    el.dispatchEvent(new Event('input', { bubbles: true }));
  });
}

export { textOf };
