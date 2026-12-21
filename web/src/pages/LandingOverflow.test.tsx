import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';
import AcademyLandingPage from '@/pages/AcademyLandingPage';
import LandingPage from '@/pages/LandingPage';
import StoreLandingPage from '@/pages/StoreLandingPage';

// 화면 폭별(320·351·375·768·1280px) 가로 넘침 방지. 테스트 환경에는 레이아웃 계산이 없어서, 그 폭에 적용되는
// 클래스(접두사 없음 + 그 폭 이하의 sm:·md:·lg:·xl: 접두사) 중 가로 자리를 고정으로 차지하는 것을 찾는다.
// 351px에서 "한 달 흐름" 단계의 pl-20(80px) 때문에 scrollWidth가 412가 되던 버그를 막는다.
// 예시 화면 안의 고정 너비(style width)는 overflow-hidden 틀 안에서 비율로 줄이므로 제외한다

const PAGES = [['/', <LandingPage key="r" />], ['/store', <StoreLandingPage key="s" />], ['/academy', <AcademyLandingPage key="a" />]] as const;
const WIDTHS = [320, 351, 375, 768, 1280];
/** Tailwind 화면 폭 접두사의 시작 폭 */
const BREAKPOINTS: Record<string, number> = { sm: 640, md: 768, lg: 1024, xl: 1280 };
/** 섹션 좌우 여백 합: 패널 바깥(px-3 / md:px-6 / lg:px-8) + 패널 안쪽(px-5 / md:px-8), 양쪽 */
const sectionPadding = (width: number) => (width >= 1024 ? (32 + 32) * 2 : width >= 768 ? (24 + 32) * 2 : (12 + 20) * 2);

const html = (path: string, page: React.ReactElement) =>
  renderToStaticMarkup(<MemoryRouter initialEntries={[path]}>{page}</MemoryRouter>);

/** 그 폭에 적용되는 클래스: 접두사 없음 + 그 폭 이하의 화면 폭 접두사 하나 (접두사는 떼고). hover: 같은 다른 접두사는 뺀다 */
const activeClasses = (markup: string, width: number) => [...markup.matchAll(/class="([^"]*)"/g)]
  .flatMap((m) => m[1].split(/\s+/))
  .flatMap((c) => {
    if (!c) return [];
    if (!c.includes(':')) return [c];
    const [prefix, rest] = c.split(':', 2);
    return BREAKPOINTS[prefix] !== undefined && BREAKPOINTS[prefix] <= width && !rest.includes(':') ? [rest] : [];
  });

const px = (value: string): number => {
  const arbitrary = /^\[(\d+(?:\.\d+)?)(rem|px)\]$/.exec(value);
  if (arbitrary) return Number(arbitrary[1]) * (arbitrary[2] === 'rem' ? 16 : 1);
  return /^\d+(\.\d+)?$/.test(value) ? Number(value) * 4 : 0;
};

/** 가로로 고정 자리를 차지하는 클래스와 그 크기(px) */
function horizontalFixed(markup: string, width = 0) {
  const widths: [string, number][] = [];
  const insets: [string, number][] = [];
  for (const c of activeClasses(markup, width)) {
    const w = /^(?:min-w|w)-(.+)$/.exec(c);
    if (w) widths.push([c, px(w[1])]);
    const pad = /^(?:pl|pr|px|ps|pe|ml|mr|mx|ms|me)-(.+)$/.exec(c);
    if (pad) insets.push([c, px(pad[1]) * (/^(px|mx)-/.test(c) ? 2 : 1)]);
  }
  return { widths, insets };
}

describe('화면 폭별 가로 넘침 없음 (320 / 351 / 375 / 768 / 1280px)', () => {
  for (const [path, page] of PAGES) {
    for (const width of WIDTHS) {
      it(`${path} @ ${width}px: 고정 너비가 패널 안 자리를 넘지 않고, 좁은 화면에 큰 좌우 들여쓰기가 없다`, () => {
        const { widths, insets } = horizontalFixed(html(path, page), width);
        const room = width - sectionPadding(width);
        expect(widths.filter(([, w]) => w > room)).toEqual([]);
        // 카드 안쪽 여백(p-6 = 24px)보다 훨씬 큰 한쪽 들여쓰기(64px 이상)는 좁은 화면(sm 미만)에서 쓰지 않는다
        if (width < BREAKPOINTS.sm) expect(insets.filter(([, w]) => w >= 64)).toEqual([]);
      });
    }
  }

  it('검사가 실제로 잡는지: pl-20, min-w-[28rem], 넓은 폭에서만 켜지는 md:w-[60rem]', () => {
    const { widths, insets } = horizontalFixed('<li class="pl-20 md:pl-0"></li><table class="w-full min-w-[28rem]"></table>');
    expect(insets).toContainEqual(['pl-20', 80]);
    expect(widths).toContainEqual(['min-w-[28rem]', 448]);
    const wide = '<div class="md:w-[60rem] hover:w-[90rem]"></div>';
    expect(horizontalFixed(wide, 375).widths).toEqual([]);
    expect(horizontalFixed(wide, 768).widths).toEqual([['w-[60rem]', 960]]);
  });
});
