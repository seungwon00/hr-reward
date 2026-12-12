import type { ReactElement } from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';

// 테스트용: 컴포넌트를 HTML 문자열로 그려 구조(링크·label 연결 등)를 확인한다 (브라우저 DOM 없이)
export function markup(element: ReactElement): string {
  return renderToStaticMarkup(<MemoryRouter>{element}</MemoryRouter>);
}

const text = (html: string) => html.replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim();

/** <label for="id">의 글자 (화면 읽기 프로그램이 읽는 체크박스 이름). 없으면 null */
export function labelFor(html: string, id: string): string | null {
  const match = new RegExp(`<label[^>]*\\bfor="${id}"[^>]*>(.*?)</label>`, 's').exec(html);
  return match ? text(match[1]) : null;
}

/** 해당 id의 <input> 태그. 없으면 null */
export function inputTag(html: string, id: string): string | null {
  return new RegExp(`<input[^>]*\\bid="${id}"[^>]*/?>`).exec(html)?.[0] ?? null;
}

/** 모든 링크의 href */
export function hrefs(html: string): string[] {
  return [...html.matchAll(/<a[^>]*\bhref="([^"]*)"/g)].map((m) => m[1].replace(/&amp;/g, '&'));
}

export { text as textOf };
