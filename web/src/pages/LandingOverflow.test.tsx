import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';
import AcademyLandingPage from '@/pages/AcademyLandingPage';
import LandingPage from '@/pages/LandingPage';
import StoreLandingPage from '@/pages/StoreLandingPage';

// 좁은 화면(320·351·375px) 가로 넘침 방지. 테스트 환경에는 레이아웃 계산이 없어서, 좁은 화면에 그대로 적용되는
// (sm:·md: 같은 접두사가 없는) 클래스 중 가로 자리를 고정으로 차지하는 것을 찾는다.
// 351px에서 "한 달 흐름" 단계의 pl-20(80px) 때문에 scrollWidth가 412가 되던 버그를 막는다.
// 예시 화면 안의 고정 너비(style width)는 overflow-hidden 틀 안에서 비율로 줄이므로 제외한다

const PAGES = [['/', <LandingPage key="r" />], ['/store', <StoreLandingPage key="s" />], ['/academy', <AcademyLandingPage key="a" />]] as const;
const WIDTHS = [320, 351, 375];
/** 섹션 좌우 여백 px-5 (20px × 2) */
const SECTION_PADDING = 40;

const html = (path: string, page: React.ReactElement) =>
  renderToStaticMarkup(<MemoryRouter initialEntries={[path]}>{page}</MemoryRouter>);

/** 접두사 없는(모든 폭에 적용되는) 클래스 */
const baseClasses = (markup: string) => [...markup.matchAll(/class="([^"]*)"/g)]
  .flatMap((m) => m[1].split(/\s+/))
  .filter((c) => c && !c.includes(':'));

const px = (value: string): number => {
  const arbitrary = /^\[(\d+(?:\.\d+)?)(rem|px)\]$/.exec(value);
  if (arbitrary) return Number(arbitrary[1]) * (arbitrary[2] === 'rem' ? 16 : 1);
  return /^\d+(\.\d+)?$/.test(value) ? Number(value) * 4 : 0;
};

/** 가로로 고정 자리를 차지하는 클래스와 그 크기(px) */
function horizontalFixed(markup: string) {
  const widths: [string, number][] = [];
  const insets: [string, number][] = [];
  for (const c of baseClasses(markup)) {
    const w = /^(?:min-w|w)-(.+)$/.exec(c);
    if (w) widths.push([c, px(w[1])]);
    const pad = /^(?:pl|pr|px|ps|pe|ml|mr|mx|ms|me)-(.+)$/.exec(c);
    if (pad) insets.push([c, px(pad[1]) * (/^(px|mx)-/.test(c) ? 2 : 1)]);
  }
  return { widths, insets };
}

describe('좁은 화면 가로 넘침 없음 (320 / 351 / 375px)', () => {
  for (const [path, page] of PAGES) {
    for (const width of WIDTHS) {
      it(`${path} @ ${width}px: 고정 너비가 화면을 넘지 않고, 큰 좌우 들여쓰기가 없다`, () => {
        const { widths, insets } = horizontalFixed(html(path, page));
        const room = width - SECTION_PADDING;
        expect(widths.filter(([, w]) => w > room)).toEqual([]);
        // 카드 안쪽 여백(p-6 = 24px)보다 훨씬 큰 한쪽 들여쓰기(64px 이상)는 좁은 화면에서 쓰지 않는다
        expect(insets.filter(([, w]) => w >= 64)).toEqual([]);
      });
    }
  }

  it('검사가 실제로 잡는지: pl-20, min-w-[28rem]', () => {
    const { widths, insets } = horizontalFixed('<li class="pl-20 md:pl-0"></li><table class="w-full min-w-[28rem]"></table>');
    expect(insets).toContainEqual(['pl-20', 80]);
    expect(widths).toContainEqual(['min-w-[28rem]', 448]);
  });
});
