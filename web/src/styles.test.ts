/// <reference types="node" />
import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

// 브라우저 없이 확인할 수 있는 범위의 CSS 회귀 검사.
// Vitest는 CSS import(?raw 포함)를 빈 문자열로 바꾸므로 파일을 직접 읽는다
const css = readFileSync(new URL('./index.css', import.meta.url), 'utf8').replace(/\r\n/g, '\n');

const block = (selectorOrAtRule: string) => {
  const start = css.indexOf(`${selectorOrAtRule} {`);
  expect(start, `${selectorOrAtRule} 규칙이 있어야 한다`).toBeGreaterThanOrEqual(0);
  return css.slice(start, css.indexOf('}', css.indexOf('{', start)) + 1);
};

describe('인쇄 (임금명세서 PDF 저장)', () => {
  it('A4, 여백 12mm', () => {
    const rule = block('@page');
    expect(rule).toContain('size: A4');
    expect(rule).toContain('margin: 12mm');
  });
});

describe('꺼진 버튼 스타일', () => {
  it('등장 애니메이션이 끝 상태(opacity 등)를 붙잡지 않는다: disabled:opacity-60이 적용되게', () => {
    const rule = block('  .animate-element');
    expect(rule).toContain('backwards');
    expect(rule).not.toMatch(/\bforwards\b|\bboth\b/);
    expect(rule).not.toContain('opacity');

    const keyframes = block('@keyframes fadeSlideIn');
    expect(keyframes).toContain('from');
    expect(keyframes).not.toContain('to {');
  });

  it('꺼진 버튼은 not-allowed 커서', () => {
    expect(block('  button:disabled')).toContain('cursor: not-allowed');
  });
});

describe('랜딩 섹션 띠 색 (보라·하늘·민트)', () => {
  /** 라이트·다크 블록에서 --band-* 값을 oklch(L C H)로 */
  const bands = (selector: string) => [...block(selector).matchAll(/--band-(violet|sky|mint): oklch\(([\d.]+) ([\d.]+) ([\d.]+)\)/g)]
    .map((m) => ({ name: m[1], l: m[2], c: m[3], h: m[4] }));

  for (const selector of [':root', '.dark']) {
    it(`${selector}: 세 띠 색은 밝기(L)·채도(C)가 같고 색상(H)만 다르다`, () => {
      const list = bands(selector);
      expect(list.map((b) => b.name).sort()).toEqual(['mint', 'sky', 'violet']);
      expect(new Set(list.map((b) => b.l)).size).toBe(1);
      expect(new Set(list.map((b) => b.c)).size).toBe(1);
      expect(new Set(list.map((b) => b.h)).size).toBe(3);
    });
  }

  it('페이드 길이: 모바일 64px(4rem), md 이상 96px(6rem)', () => {
    expect(block(':root')).toContain('--band-fade: 4rem');
    expect(css).toMatch(/@media \(min-width: 48rem\) \{\n {2}:root \{ --band-fade: 6rem; \}/);
  });
});
