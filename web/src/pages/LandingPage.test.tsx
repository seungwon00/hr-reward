import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import AcademyLandingPage from '@/pages/AcademyLandingPage';
import LandingPage from '@/pages/LandingPage';
import StoreLandingPage from '@/pages/StoreLandingPage';
import { textOf } from '@/test/markup';
import { toneAt } from '@/lib/landing';

const auth = vi.hoisted(() => ({ isLoggedIn: vi.fn(() => false) }));
vi.mock('@/api/auth', async (original) => ({ ...(await original<typeof import('@/api/auth')>()), isLoggedIn: auth.isLoggedIn }));

afterEach(() => auth.isLoggedIn.mockReturnValue(false));

const html = (path: string, page: React.ReactElement) =>
  renderToStaticMarkup(<MemoryRouter initialEntries={[path]}>{page}</MemoryRouter>);
/** 크게 그린 "내 일터로" 버튼(/stores, text-lg)이 있는지 */
const bigWorkplaceButton = (markup: string) =>
  [...markup.matchAll(/<a\b[^>]*>/g)].some((m) => m[0].includes('href="/stores"') && m[0].includes('text-lg'));
const hrefs = (markup: string) => [...markup.matchAll(/<a[^>]*\bhref="([^"]*)"/g)].map((m) => m[1]);
/**
 * 그라데이션 예외 목록: 원래 브랜드 로고, 추천 요금 카드(프로 연간)의 테두리. 시각 규칙 검사에서 이 둘만 뺀다
 */
const withoutLogo = (markup: string) => withoutBandFade(markup)
  .replace(/<a[^>]*aria-label="HR Reward 홈"[^>]*>.*?<\/a>/gs, '')
  .replace(/<div data-gradient-exception="" data-featured-plan="" class="[^"]*"/g, '<div');
/**
 * 섹션 띠 세로 페이드 예외: 색 섹션 <section>의 style 배경만, 색은 흰색(--background)과 그 섹션 띠 색(--band-<tone>) 두 개만.
 * 규칙에 맞는 것만 지우므로, 남은 gradient는 모두 위반이다
 */
const BAND_FADE = /<section([^>]*) data-tone="(violet|sky|mint)" style="background-image:linear-gradient\(to bottom, var\(--background\), var\(--band-(\w+)\) var\(--band-fade\), var\(--band-\3\) calc\(100% - var\(--band-fade\)\), var\(--background\)\)"/g;
const withoutBandFade = (markup: string) =>
  markup.replace(BAND_FADE, (all, before: string, tone: string, band: string) => (tone === band ? `<section${before} data-tone="${tone}"` : all));
const LOGO = /<a[^>]*aria-label="HR Reward 홈"[^>]*><span class="([^"]*)"/g;
/** 섹션별 배경과 그 안 둥근 카드의 클래스 */
const sectionCards = (markup: string) => [...markup.matchAll(/<section(?: id="([^"]*)")?[^>]*data-tone="(\w+)"[^>]*>(.*?)<\/section>/gs)]
  .map((m) => ({ id: m[1], tone: m[2], text: textOf(m[3]), cards: [...m[3].matchAll(/data-card="" class="([^"]*)"/g)].map((c) => c[1]) }));
/** 카드: 어느 섹션이든 흰 바탕 + 연회색 1px 테두리, 그림자 없음 */
const expectWhiteCards = (cards: string[]) => {
  for (const c of cards) {
    expect(c).toMatch(/rounded-2xl border border-border bg-background/);
    expect(c).not.toContain('bg-muted');
    expect(c).not.toMatch(/shadow-(md|lg|xl)/);
  }
};
/** 섹션마다 [배경 이름, style, <section> 클래스] */
const sectionBands = (markup: string) => [...markup.matchAll(/<section[^>]*data-tone="(\w+)"(?: style="([^"]*)")? class="([^"]*)"/g)]
  .map((m) => ({ tone: m[1], style: m[2] ?? '', section: m[3] }));
/** 배경 style에 쓰인 색 변수 (--band-fade는 길이라 뺀다) */
const styleColors = (style: string) => [...new Set([...style.matchAll(/var\(--([\w-]+)\)/g)].map((m) => m[1]).filter((v) => v !== 'band-fade'))];
/** 업종 고르기 카드: 카드 전체가 링크(<a>) 하나 */
const choiceCards = (markup: string) => [...markup.matchAll(/<li class="flex"><a ([^>]*)>(.*?)<\/a><\/li>/gs)].map((m) => ({
  attrs: m[1], className: /class="([^"]*)"/.exec(m[1])![1], tone: /data-tone="(\w+)"/.exec(m[1])![1], inner: m[2],
}));
/** 표 칸의 표시: 그림 표시(role="img")는 aria-label, 아니면 글자 */
const mark = (cell: string) => /aria-label="([^"]+)"/.exec(cell)?.[1] ?? textOf(cell);
/** 준비 중 섹션(점선 카드)의 글자 */
const comingSoon = (markup: string) => textOf(/data-testid="coming-soon">(.*?)<\/ul>/s.exec(markup)?.[1] ?? '');

describe('첫 화면 / (설계 7.1)', () => {
  it('짧은 소개 + "매장이에요 / 학원이에요" 카드 두 개, 시작하기·로그인', () => {
    const markup = html('/', <LandingPage />);
    const choices = [...markup.matchAll(/<a[^>]*data-testid="industry-choice"[^>]*>/g)].map((m) => /href="([^"]*)"/.exec(m[0])![1]);
    expect(choices).toEqual(['/store', '/academy']);
    expect(textOf(markup)).toContain('매장이에요');
    expect(textOf(markup)).toContain('학원이에요');
    expect(hrefs(markup)).toEqual(expect.arrayContaining(['/signup', '/login']));
  });

  it('업종 카드: lg(1024px) 이상은 사물 그림 55% | 화면 조각 45%로 나란히(겹치지 않게), lg 미만은 그림만. 그 아래 제목·대표 기능 3개', () => {
    const markup = html('/', <LandingPage />);
    expect(withoutLogo(markup)).not.toMatch(/gradient|bg-clip-text|blur-3xl|<img/);
    const cards = choiceCards(markup).map((c) => c.inner);
    expect(cards).toHaveLength(2);
    expect(cards.map((c) => [...c.matchAll(/<figcaption[^>]*>(.*?)<\/figcaption>/g)].map((m) => textOf(m[1])))).toEqual([
      ['예시 화면 · 사장님의 오늘 출퇴근 현황'], ['예시 화면 · 학원 입구 태블릿'],
    ]);
    for (const c of cards) {
      expect(c).toMatch(/<svg[^>]*class="il-scene[^"]*"[^>]*aria-hidden="true"|<svg[^>]*aria-hidden="true"[^>]*class="il-scene/);
      expect((c.match(/<li class="flex items-start gap-2">/g) ?? []).length).toBe(3);
      expect(c).toMatch(/class="grid [^"]*lg:grid-cols-\[minmax\(0,55fr\)_minmax\(0,45fr\)\][^"]*bg-scene-(store|academy)/);
      expect(c).not.toMatch(/\bmd:grid-cols/);
      expect(c).not.toMatch(/il-scene[^"]*absolute/);
      expect(c).toMatch(/<div class="hidden min-w-0 lg:block"><figure/);
    }
  });

  it('업종 카드 강조: 두 카드 같은 규칙, 브랜드 보라 하나 (흰 바탕·연회색 1px → hover·focus-visible 보라 2px·옅은 보라 그림자·위로)', () => {
    const cards = choiceCards(html('/', <LandingPage />));
    expect(cards.map((c) => c.tone)).toEqual(['store', 'academy']);
    expect(cards[0].className).toBe(cards[1].className);
    for (const c of cards) {
      const classes = c.className.split(' ');
      // 평소: 흰 바탕, 연회색 1px (md 미만은 hover가 없어 한 단계 진한 회색)
      expect(classes).toEqual(expect.arrayContaining(['bg-background', 'border', 'border-foreground/20', 'md:border-border']));
      // hover·focus-visible: 보라 테두리 + 1px ring = 2px, 아주 옅은 보라 그림자, 위로(motion-safe만), 보라 포커스 링
      for (const state of ['hover', 'focus-visible']) {
        expect(classes).toEqual(expect.arrayContaining([`${state}:border-accent-strong`, `${state}:ring-1`, `${state}:ring-accent-strong`,
          `${state}:shadow-[0_14px_24px_-16px]`, `${state}:shadow-accent-strong/25`, `motion-safe:${state}:-translate-y-1`]));
      }
      expect(classes).toEqual(expect.arrayContaining(['focus-visible:outline-accent-strong', 'focus-visible:outline-2', 'duration-200']));
      expect(classes.filter((x) => x.includes('translate') && !x.startsWith('motion-safe:'))).toEqual([]);
      // 업종 색 테두리·회색 바탕 층 없음
      expect(c.className).not.toMatch(/pal-(yellow|sky)|bg-muted/);
      // 화살표: 회색 테두리 원(늘 보임) → 보라로 채워지며 오른쪽으로 4px
      const arrow = /<span aria-hidden="true" data-testid="choice-arrow" class="([^"]*)"/.exec(c.inner)![1].split(' ');
      expect(arrow).toEqual(expect.arrayContaining(['border-border', 'text-muted-foreground', 'group-hover:bg-accent-strong',
        'group-focus-visible:bg-accent-strong', 'motion-safe:group-hover:translate-x-1', 'motion-safe:group-focus-visible:translate-x-1']));
      expect(arrow.join(' ')).not.toMatch(/pal-|\bhidden\b|opacity-0/);
    }
    // 업종 구분은 그림 바탕 톤으로만 (채도 낮은 아이보리 / 라벤더 회색)
    expect(cards.map((c) => /class="grid [^"]*(bg-scene-\w+)/.exec(c.inner)![1])).toEqual(['bg-scene-store', 'bg-scene-academy']);
  });

  it('업종 카드는 링크 하나: 안쪽에 다른 링크·버튼 없음, 이름은 제목·설명은 한 줄 소개 (Tab으로 카드에 포커스)', () => {
    const cards = choiceCards(html('/', <LandingPage />));
    for (const c of cards) {
      expect(c.inner).not.toMatch(/<(a|button)\b/);
      expect(c.attrs).not.toMatch(/tabindex="-1"/);
      const title = /aria-labelledby="([^"]+)"/.exec(c.attrs)![1];
      const sub = /aria-describedby="([^"]+)"/.exec(c.attrs)![1];
      expect(c.inner).toMatch(new RegExp(`<h2 id="${title}"[^>]*>${c.tone === 'store' ? '매장이에요' : '학원이에요'}</h2>`));
      expect(c.inner).toContain(`<p id="${sub}"`);
    }
  });

  it('색: 첫 화면 뒤 색 섹션은 옅은 보라·하늘·민트 띠, 예시 화면 상태 칩은 색과 글자를 함께', () => {
    const markup = html('/', <LandingPage />);
    const tones = [...markup.matchAll(/<section[^>]*data-tone="(\w+)"/g)].map((m) => m[1]);
    expect(new Set(tones)).toEqual(new Set(['plain', 'violet', 'sky', 'mint']));
    expect(markup).toMatch(/bg-ok-soft text-ok[^"]*">대상</);
    expect(markup).toMatch(/bg-warn-soft text-warn[^"]*">지각</);
    expect(markup).toMatch(/bg-pal-violet-soft text-accent-strong[^"]*">근무 중</);
  });

  it('첫 화면 설명은 무엇을 하는 서비스인지, "어떤 곳에서 쓰시나요?"는 업종 카드 바로 위', () => {
    const markup = html('/', <LandingPage />);
    const text = textOf(markup);
    expect(text).toContain('알바 매장과 학원을 위한 근무표·출퇴근·급여·보상 관리 서비스예요.');
    const question = text.indexOf('어떤 곳에서 쓰시나요?');
    expect(question).toBeGreaterThan(text.indexOf('로그인'));
    expect(text.slice(question).indexOf('매장이에요')).toBeGreaterThan(0);
    expect(markup).toMatch(/어떤 곳에서 쓰시나요\?.*?<\/p><ul class="grid gap-5/s);
  });

  it('HR Reward가 다른 점: 업종 카드 바로 아래, 둥근 카드 3장(아이콘), 비교는 엑셀·메신저까지만', () => {
    const markup = html('/', <LandingPage />);
    const why = /<section id="why"[^>]*>.*?<\/section>/s.exec(markup)![0];
    const cards = [...why.matchAll(/data-card="" class="[^"]*rounded-2xl border border-border bg-\w+[^"]*">(.*?)<\/div><\/div><\/li>/gs)].map((m) => m[1]);
    expect(cards).toHaveLength(3);
    expect(cards.map((c) => textOf(/<h3[^>]*>(.*?)<\/h3>/.exec(c)![1]))).toEqual(['근태가 보상으로', '계산은 법 기준으로', '가입·설치 부담 없이']);
    for (const c of cards) expect(c).toMatch(/<svg[^>]*aria-hidden="true"/);
    const text = textOf(why);
    for (const t of ['보상 대상이 자동으로 계산', '승인하면 쿠폰으로 지급', '최저임금', '임금명세서', '앱 설치 없이', '출석 번호(PIN)']) expect(text).toContain(t);
    expect(text).toMatch(/엑셀|메신저/);
    // 업종 카드가 든 첫 섹션 바로 다음
    const sections = [...markup.matchAll(/<section\b[^>]*>/g)].map((m) => /id="([^"]+)"/.exec(m[0])?.[1]);
    expect(sections[1]).toBe('why');
  });

  it('첫 화면 다음 섹션 순서: 다른 점 → 한 달 흐름 → 계산은 법대로 → 누가 어떤 화면 → 비교표 → 요금 → FAQ', () => {
    const markup = html('/', <LandingPage />);
    const text = textOf(markup);
    const order = ['HR Reward가 다른 점', '한 달이 이렇게 흘러가요', '계산은 법대로', '누가 어떤 화면을 쓰나요', '매장과 학원, 이렇게 달라요', '베타 기간에는 모든 기능이 무료예요', '자주 묻는 질문']
      .map((t) => text.indexOf(t));
    expect(order.every((i) => i > 0)).toBe(true);
    expect(order).toEqual([...order].sort((a, b) => a - b));
    const flow = /id="how-it-works".*?<\/section>/s.exec(markup)![0];
    expect((flow.match(/data-testid="demo"/g) ?? []).length).toBe(4);
    const roles = /id="roles".*?<\/section>/s.exec(markup)![0];
    expect((roles.match(/data-testid="demo"/g) ?? []).length).toBe(3);
  });

  const compareRows = () => [...html('/', <LandingPage />)
    .matchAll(/<tr class="([^"]*)"><th scope="row" class="([^"]*)">(.*?)<\/th><td[^>]*>(.*?)<\/td><td[^>]*>(.*?)<\/td><\/tr>/gs)]
    .map((m) => ({ tr: m[1], th: m[2], label: m[3], store: mark(m[4]), academy: mark(m[5]) }));
  const labelText = (label: string) => textOf(label.replace(/<span[^>]*>학원 전용<\/span>/, ''));

  it('비교표: 학원만 기능과 준비 중 표시가 맞다 (지원 = 초록 원 체크, 없음 = 옅은 "—", 준비 중 = 회색 칩)', () => {
    const rows = compareRows().map((r) => [labelText(r.label), r.store, r.academy]);
    expect(rows).toContainEqual(['입구 태블릿 출석 (PIN)', '없음', '지원']);
    expect(rows).toContainEqual(['학생 포인트 · 교환', '없음', '지원']);
    expect(rows).toContainEqual(['위치 출근 인증', '준비 중', '없음']);
    expect(rows).toContainEqual(['학부모 조회·알림', '없음', '준비 중']);
    expect(rows).toContainEqual(['급여 계산 · 임금명세서', '지원', '지원']);
    const markup = html('/', <LandingPage />);
    expect(markup).toMatch(/<span role="img" aria-label="지원" class="[^"]*rounded-full bg-ok-soft text-ok">/);
    expect(markup).toMatch(/<span role="img" aria-label="없음" class="[^"]*">—<\/span>/);
  });

  it('비교표 모양: 흰 둥근 카드 안, 열 제목은 업종 색 칩, 그룹 띠, 업종 전용 줄은 옅은 업종 색 + 굵게, 공통 줄은 작게', () => {
    const markup = html('/', <LandingPage />);
    const compare = /id="compare".*?<\/section>/s.exec(markup)![0];
    expect(compare).toMatch(/data-card="" class="rounded-2xl border border-border bg-(background|muted)[^"]*"><table/);
    expect(compare).not.toMatch(/min-w-\[/);
    expect(compare).toMatch(/bg-pal-yellow-soft[^"]*">알바 매장</);
    expect(compare).toMatch(/bg-pal-sky-soft[^"]*">학원</);
    expect([...compare.matchAll(/<th scope="rowgroup"[^>]*class="([^"]*)">([^<]*)</g)].map((m) => [m[2], /bg-pal-\w+-soft/.exec(m[1])?.[0]]))
      .toEqual([['공통', 'bg-pal-violet-soft'], ['매장만', 'bg-pal-yellow-soft'], ['학원만', 'bg-pal-sky-soft']]);
    const rows = compareRows();
    const row = (label: string) => rows.find((r) => labelText(r.label) === label)!;
    expect(row('위치 출근 인증').tr).toContain('bg-pal-yellow-soft/40');
    expect(row('반·시간표 · 휴원일').tr).toContain('bg-pal-sky-soft/40');
    expect(row('반·시간표 · 휴원일').th).toContain('font-semibold');
    expect(row('월 근태 마감').tr).toContain('text-sm');
    expect(row('월 근태 마감').th).toContain('py-2');
    // 작은 보라 "학원 전용" 배지는 두 줄에만
    expect(rows.filter((r) => r.label.includes('학원 전용')).map((r) => labelText(r.label)))
      .toEqual(['입구 태블릿 출석 (PIN)', '학생 포인트 · 교환']);
  });

  it('둥근 테두리 카드: 다른 점 3·한 달 흐름 4·누가 어떤 화면 3·비교표·요금 3, 바탕은 모두 흰색, 그림자 없음', () => {
    const markup = html('/', <LandingPage />);
    const sections = sectionCards(markup);
    for (const [id, count] of [['why', 3], ['how-it-works', 4], ['roles', 3], ['compare', 1], ['pricing', 3]] as const) {
      const section = sections.find((x) => x.id === id)!;
      expect(section.cards).toHaveLength(count);
      expectWhiteCards(section.cards);
    }
    // 업종 카드는 흰 바탕 (그림 칸만 낮은 채도 톤)
    for (const c of choiceCards(markup)) expect(c.className).toContain('bg-background');
    // 단계 번호는 카드 안 위쪽, 좁은 화면 왼쪽 들여쓰기(pl-20) 없음
    const flow = /id="how-it-works".*?<\/section>/s.exec(markup)![0];
    expect(flow).not.toMatch(/\bpl-20\b/);
    expect(flow).toMatch(/data-card=""[^>]*><span class="[^"]*rounded-full[^"]*">1<\/span>/);
  });

  it('요금: /store·/academy와 같은 카드 3장(무료·프로 월간·프로 연간 추천), 두 업종 공통 항목만, 자세히 링크', () => {
    const markup = html('/', <LandingPage />);
    const pricing = /id="pricing".*?<\/section>/s.exec(markup)![0];
    const text = textOf(pricing);
    expect(text).toContain('베타 기간에는 모든 기능이 무료예요');
    for (const t of ['0원', '9,900원', '99,000원', '추천', '2개월 무료', '근태 엑셀 내보내기', '매장·학원당', '직원·강사 5명까지']) expect(text).toContain(t);
    expect(text).toContain('준비 중');
    // 한 업종에만 있는 항목(매장 위치 출근 인증)은 빼고
    expect(text).not.toContain('출근 인증');
    const cards = [...pricing.matchAll(/data-card="" class="([^"]*)"/g)].map((m) => m[1]);
    expect(cards).toHaveLength(3);
    // 추천 카드는 프로 연간 하나 (강조 모양은 아래 "추천 카드" 테스트)
    expect([...pricing.matchAll(/data-featured-plan=""/g)]).toHaveLength(1);
    expect(hrefs(pricing)).toEqual(expect.arrayContaining(['/store#pricing', '/academy#pricing']));
  });

  it('로고: 로그인·회원가입과 같은 원래 브랜드 로고 (랜딩 전용 단색 로고 없음)', () => {
    for (const markup of [html('/', <LandingPage />), html('/store', <StoreLandingPage />), html('/academy', <AcademyLandingPage />)]) {
      const logos = [...markup.matchAll(LOGO)].map((m) => m[1]);
      expect(logos.length).toBeGreaterThanOrEqual(2);
      for (const l of logos) expect(l).toContain('bg-gradient-to-br from-violet-600 to-sky-400');
    }
  });

  it('계산은 법대로: 과장 없이 (4대보험은 근사치, 신고를 대신하지 않음, "노무사" 같은 말 없음)', () => {
    const text = textOf(html('/', <LandingPage />));
    expect(text).toContain('4대보험은 근사치로 계산해요');
    expect(text).toContain('4대보험·세금 신고를 대신하지는 않아요');
    expect(text).toContain('근무 4시간 이상이면 30분, 8시간 이상이면 1시간 이상 휴게를 근무표에서 안내해요');
    expect(text).not.toMatch(/노무사|검토|인증받|보장/);
  });

  it('로그인한 사용자에게는 "내 일터로" 버튼을 크게', () => {
    auth.isLoggedIn.mockReturnValue(true);
    const markup = html('/', <LandingPage />);
    expect(bigWorkplaceButton(markup)).toBe(true);
    expect(textOf(markup)).toContain('내 일터로');
    expect(hrefs(markup)).not.toContain('/login');
  });
});

describe('업종별 랜딩 공통', () => {
  for (const [path, page] of [['/store', <StoreLandingPage key="s" />], ['/academy', <AcademyLandingPage key="a" />]] as const) {
    it(`${path}: 기능·요금·FAQ 섹션이 있고 요금은 지금 가격·베타 무료 문구 그대로`, () => {
      const markup = html(path, page);
      for (const id of ['features', 'pricing', 'faq']) expect(markup).toContain(`id="${id}"`);
      const text = textOf(markup);
      expect(text).toContain('베타 기간에는 모든 기능이 무료예요');
      expect(text).toContain('9,900원');
      expect(text).toContain('99,000원');
    });

    it(`${path}: 로그인하면 첫 화면 버튼이 크게 "내 일터로"`, () => {
      auth.isLoggedIn.mockReturnValue(true);
      expect(bigWorkplaceButton(html(path, page))).toBe(true);
      auth.isLoggedIn.mockReturnValue(false);
      expect(bigWorkplaceButton(html(path, page))).toBe(false);
    });

    it(`${path}: 예시 화면은 장식(aria-hidden·inert) + 작은 회색 캡션 "예시 화면 · …"`, () => {
      const markup = html(path, page);
      const demos = [...markup.matchAll(/<figure[^>]*data-testid="demo"[^>]*>(.*?)<\/figure>/gs)].map((m) => m[1]);
      expect(demos.length).toBeGreaterThanOrEqual(5);
      for (const demo of demos) {
        expect(demo).toMatch(/<div[^>]*aria-hidden="true"[^>]*inert/);
        expect(demo).toMatch(/<figcaption class="text-xs text-muted-foreground">예시 화면 · /);
      }
    });

    it(`${path}: 시각 규칙 - 그라데이션·흐린 색 덩어리·반짝이 배지·이미지 없음, 첫 화면은 왼쪽 정렬과 굵기 대비 제목`, () => {
      const markup = html(path, page);
      expect(withoutLogo(markup)).not.toMatch(/gradient|bg-clip-text|blur-3xl|rounded-3xl|<img/);
      expect(markup).not.toContain('lucide-sparkles');
      expect(markup).toMatch(/<h1[^>]*><span class="block font-light[^"]*">[^<]+<\/span><span class="block font-bold">/);
      // 첫 화면 글 영역(제목이 든 칸)은 왼쪽 정렬
      const heroText = /<section[^>]*>.*?<div class="([^"]*)"><p[^>]*>[^<]*<\/p><h1/s.exec(markup)![1];
      expect(heroText).toContain('items-start');
      expect(heroText).not.toContain('text-center');
    });

    it(`${path}: 기능 띠(marquee) 없음, 섹션은 색 띠(보라·하늘·민트)와 흰색 번갈아, 고민은 큰 번호 01·02·03`, () => {
      const markup = html(path, page);
      expect(markup).not.toContain('marquee');
      const tones = [...markup.matchAll(/<section[^>]*data-tone="(\w+)"/g)].map((m) => m[1]);
      expect(tones.length).toBeGreaterThanOrEqual(6);
      tones.forEach((t, i) => expect(t).toBe(toneAt(i, tones.length)));
      expect(markup).toMatch(/<span aria-hidden="true" class="[^"]*text-accent-strong\/25[^"]*text-6xl">01<\/span>/);
      expect(textOf(markup)).toContain('한 달이 이렇게 흘러가요');
    });

    it(`${path}: 고민 3가지·한 달 흐름·요금은 같은 둥근 카드, 바탕은 흰색`, () => {
      const sections = sectionCards(html(path, page));
      for (const title of ['의 고민 3가지', '한 달이 이렇게 흘러가요', '베타 기간에는 모든 기능이 무료예요']) {
        const s = sections.find((x) => x.text.includes(title))!;
        expect(s.cards.length).toBeGreaterThanOrEqual(3);
        expectWhiteCards(s.cards);
      }
    });

    it(`${path}: 요금표의 출퇴근 수정 요청·승인은 "준비 중"이 아니다`, () => {
      const items = [...html(path, page).matchAll(/<li[^>]*>(.*?)<\/li>/gs)].map((m) => textOf(m[1]));
      const correction = items.filter((t) => t.startsWith('출퇴근 수정 요청·승인'));
      expect(correction.length).toBeGreaterThan(0);
      for (const t of correction) expect(t).not.toContain('준비 중');
    });
  }
});

describe('/store: 알바 매장 전용', () => {
  const markup = () => html('/store', <StoreLandingPage />);

  it('기능 순서: 근무표 → 출퇴근 → 주휴·급여 → 보상 쿠폰, 매장 용어', () => {
    const text = textOf(markup());
    const order = ['근무표', '출퇴근', '주휴·급여', '보상 쿠폰', '직원에게는'].map((k) => text.indexOf(k, text.indexOf('주요 기능')));
    expect(order).toEqual([...order].sort((a, b) => a - b));
    expect(text).toContain('사장님의 고민 3가지');
    expect(text).not.toContain('원장님');
  });

  it('학원 기능은 나오지 않고, 준비 중은 아직 없는 기능만(위치 출근 인증 등)', () => {
    const text = textOf(markup());
    expect(text).not.toContain('태블릿 출석');
    expect(text).not.toContain('학생');
    expect(comingSoon(markup())).toContain('위치 출근 인증');
  });

  it('FAQ는 매장 질문', () => {
    const text = textOf(markup());
    expect(text).toContain('5인 미만 매장도 쓸 수 있나요?');
    expect(text).not.toContain('학생도 가입해야 하나요?');
  });
});

describe('/academy: 학원 전용', () => {
  const markup = () => html('/academy', <AcademyLandingPage />);

  it('태블릿 출석·학생 포인트는 본 기능이고 "준비 중"이 아니다', () => {
    const soon = comingSoon(markup());
    const text = textOf(markup());
    expect(text).toContain('태블릿 출석');
    expect(text).toContain('학생 포인트·교환');
    expect(soon).not.toContain('태블릿');
    expect(soon).not.toContain('포인트 보상');
  });

  it('준비 중은 학부모 조회·알림과 학생 본인 계정만', () => {
    const soon = comingSoon(markup());
    expect(soon).toContain('학부모 조회·알림');
    expect(soon).toContain('학생 본인 계정');
    expect(soon).not.toContain('위치 출근 인증');
  });

  it('기능 순서: 태블릿 출석 → 학생 포인트·교환 → 반·시간표 → 강사 근무·급여, 원장님·강사 용어', () => {
    const text = textOf(markup());
    const from = text.indexOf('주요 기능');
    const order = ['태블릿 출석', '학생 포인트·교환', '반·시간표', '강사 근무·급여'].map((k) => text.indexOf(k, from));
    expect(order.every((i) => i > 0)).toBe(true);
    expect(order).toEqual([...order].sort((a, b) => a - b));
    expect(text).toContain('원장님의 고민 3가지');
    expect(text).not.toContain('사장님');
  });

  it('FAQ는 학원 질문, 학생은 계정 없이 PIN으로 출석, 요금에 학생 기능 안내', () => {
    const text = textOf(markup());
    expect(text).toContain('학생도 가입해야 하나요?');
    expect(text).toContain('포인트로 바꾼 쿠폰은 어떻게 쓰나요?');
    expect(text).not.toContain('5인 미만 매장도 쓸 수 있나요?');
    expect(text).toContain('출석 번호(PIN)만 누르면 등원·하원이 기록돼요. 학생 계정은 필요 없어요.');
    expect(text).toContain('학생 출석·포인트 기능도 베타 기간에는 모두 무료예요');
  });

  it('요금표에 학원과 맞지 않는 "출근 인증"(알바 매장 위치 인증)은 없다', () => {
    expect(textOf(markup())).not.toContain('출근 인증');
    expect(textOf(html('/store', <StoreLandingPage />))).toContain('매장 출근 인증');
  });
});

describe('섹션 배경 리듬 (/, /store, /academy)', () => {
  const PAGES = [['/', <LandingPage key="r" />], ['/store', <StoreLandingPage key="s" />], ['/academy', <AcademyLandingPage key="a" />]] as const;
  /** 첫 화면(흰) + 배경이 있는 섹션들 + 마지막 시작하기(진한 보라 패널 = 색) */
  const rhythm = (markup: string) => ['plain', ...sectionCards(markup).map((x) => x.tone), 'cta'];

  for (const [path, page] of PAGES) {
    it(`${path}: 색 섹션과 흰 섹션을 번갈아(시작하기 패널까지 색 섹션 연속 없음), 색은 보라 → 하늘 → 민트 순서`, () => {
      const tones = rhythm(html(path, page));
      for (let i = 1; i < tones.length; i++) expect(tones[i] !== 'plain' && tones[i - 1] !== 'plain').toBe(false);
      // 흰 섹션 연속은 시작하기 바로 앞(마지막 섹션을 흰색으로 맞춘 자리) 한 곳만
      const lastSection = tones.length - 2;
      for (let i = 1; i < lastSection; i++) expect(tones[i] === 'plain' && tones[i - 1] === 'plain').toBe(false);
      const colors = tones.slice(1, -1).filter((t) => t !== 'plain');
      colors.forEach((c, i) => expect(c).toBe(['violet', 'sky', 'mint'][i % 3]));
    });

    it(`${path}: 시작하기(진한 보라) 바로 앞 FAQ는 흰 섹션`, () => {
      const markup = html(path, page);
      const sections = sectionCards(markup);
      expect(sections.at(-1)!.id).toBe('faq');
      expect(sections.at(-1)!.tone).toBe('plain');
      // FAQ 다음이 바로 시작하기 패널
      expect(markup).toMatch(/<section id="faq"[^>]*>.*?<\/section>(?:<\/div>)?<section data-final-cta=""/s);
    });

    it(`${path}: 색 섹션은 화면 끝까지 꽉 찬 띠(좌우 여백·둥근 모서리 없음), 내용은 가운데 컨테이너`, () => {
      const markup = html(path, page);
      const bands = sectionBands(markup);
      expect(bands).toHaveLength(sectionCards(markup).length);
      for (const b of bands) {
        expect(b.section).not.toMatch(/rounded|(^|\s)(px-3|bg-)/);
        expect(b.section).toMatch(/(^|\s)px-5(\s|$)/);
        expect(b.section).toContain('md:px-8');
      }
      expect(markup).not.toContain('data-panel="" class="rounded-[2rem] px-5 py-20 md:px-8 md:py-28 bg-pal');
      // 내용 컨테이너는 가운데 max-w-6xl
      expect(markup).toMatch(/<section[^>]*data-tone="violet"[^>]*><div class="mx-auto flex max-w-6xl/);
    });

    it(`${path}: 띠 위·아래는 흰색 → 띠 색 세로 페이드 (색은 흰색과 그 띠 색 두 개만), 흰 섹션은 배경 없음`, () => {
      const bands = sectionBands(html(path, page));
      for (const b of bands) {
        if (b.tone === 'plain') {
          expect(b.style).toBe('');
          continue;
        }
        expect(b.style).toMatch(/^background-image:linear-gradient\(to bottom, /);
        expect(styleColors(b.style).sort()).toEqual(['background', `band-${b.tone}`].sort());
        // 흰색으로 시작해 흰색으로 끝나고, 페이드 길이만큼만 바뀐다
        expect(b.style).toContain('var(--background), var(--band-');
        expect(b.style).toMatch(/var\(--background\)\)$/);
        expect(b.style).toContain('var(--band-fade)');
      }
      // 페이드 구간(모바일 64px, md 96px)보다 위아래 여백(112px, 160px)이 커서 내용이 겹치지 않는다
      for (const b of bands) {
        expect(b.section).toMatch(/(^|\s)py-28(\s|$)/);
        expect(b.section).toContain('md:py-40');
      }
    });

    it(`${path}: 그라데이션 예외 검사가 규칙 밖 페이드는 잡는다`, () => {
      const ok = '<section id="x" data-tone="sky" style="background-image:linear-gradient(to bottom, var(--background), var(--band-sky) var(--band-fade), var(--band-sky) calc(100% - var(--band-fade)), var(--background))" class="a">';
      expect(withoutBandFade(ok)).not.toContain('gradient');
      // 다른 띠 색이 섞이면 예외가 아니다
      expect(withoutBandFade(ok.replace('data-tone="sky"', 'data-tone="mint"'))).toContain('gradient');
      expect(withoutBandFade(ok.replace('var(--band-sky) calc', 'var(--band-mint) calc'))).toContain('gradient');
    });

    it(`${path}: 카드 바탕은 모두 흰색 (흰 섹션의 회색 카드 없음)`, () => {
      const cards = [...html(path, page).matchAll(/data-card="" class="([^"]*)"/g)].map((m) => m[1]);
      expect(cards.length).toBeGreaterThan(0);
      expectWhiteCards(cards);
    });

    it(`${path}: 마지막 시작하기는 진한 보라 단색 패널 + 흰 글씨 + 흰 버튼 (그라데이션 아님)`, () => {
      const final = /<section data-final-cta="" class="([^"]*)"><div data-panel="" class="([^"]*)">(.*?)<\/section>/s.exec(html(path, page))!;
      const [, outer, panel, inner] = final;
      expect(outer).not.toMatch(/(^|\s)bg-/);
      expect(panel).toContain('rounded-[2rem]');
      expect(panel).toContain('bg-accent-strong');
      expect(panel).toContain('text-accent-strong-foreground');
      expect(final[0]).not.toMatch(/gradient/);
      const button = /<a [^>]*class="([^"]*)"/.exec(inner)![1];
      expect(button).toContain('bg-accent-strong-foreground');
      expect(button).toContain('text-accent-strong');
    });

    it(`${path}: 요금 섹션은 흰 배경 (추천 카드 보라 테두리가 잘 보이게)`, () => {
      expect(sectionCards(html(path, page)).find((x) => x.id === 'pricing')!.tone).toBe('plain');
    });
  }

  it('/: 다른 점(보라) → 한 달 흐름(흰) → 계산은 법대로(하늘) → 누가 어떤 화면(흰) → 비교표(민트) → 요금(흰) → FAQ(흰)', () => {
    expect(sectionCards(html('/', <LandingPage />)).map((x) => [x.id, x.tone])).toEqual([
      ['why', 'violet'], ['how-it-works', 'plain'], ['law', 'sky'], ['roles', 'plain'], ['compare', 'mint'], ['pricing', 'plain'], ['faq', 'plain'],
    ]);
  });

  it('toneAt: 섹션 수가 몇 개든 색 섹션이 붙지 않고, 색은 차례로 돌고, 마지막은 흰색', () => {
    for (let count = 1; count <= 20; count++) {
      const tones = Array.from({ length: count }, (_, i) => toneAt(i, count));
      for (let i = 1; i < count; i++) expect(tones[i] === 'plain' || tones[i - 1] === 'plain').toBe(true);
      expect(tones.at(-1)).toBe('plain');
      tones.filter((t) => t !== 'plain').forEach((c, i) => expect(c).toBe(['violet', 'sky', 'mint'][i % 3]));
      // 마지막 말고는 원래 번갈아 배정 그대로
      tones.slice(0, -1).forEach((t, i) => expect(t).toBe(i % 2 === 1 ? 'plain' : ['violet', 'sky', 'mint'][(i / 2) % 3]));
    }
  });
});

describe('요금 "프로 연간(추천)" 카드만 예외로 강조 (/, /store, /academy 공통)', () => {
  const PAGES = [['/', <LandingPage key="r" />], ['/store', <StoreLandingPage key="s" />], ['/academy', <AcademyLandingPage key="a" />]] as const;
  for (const [path, page] of PAGES) {
    it(`${path}: 로고와 같은 보라→파랑 2px 그라데이션 테두리, 아래쪽 옅은 보라 그림자, 위쪽에 걸친 보라 "추천" 배지, 보라 가격, 3열에서 살짝 위로`, () => {
      const pricing = /<section id="pricing".*?<\/section>/s.exec(html(path, page))![0];
      const featured = /<div data-gradient-exception="" data-featured-plan="" class="([^"]*)"><span class="([^"]*)">추천<\/span>(.*)/s.exec(pricing)!;
      const [, frame, badge, rest] = featured;
      expect(frame).toContain('bg-gradient-to-br from-violet-600 to-sky-400');
      expect(frame).toContain('p-[2px]');
      expect(frame).toMatch(/shadow-\[0_\d+px_\d+px_-\d+px\] shadow-violet-600\/\d+/);
      expect(frame).toContain('xl:-translate-y-3');
      expect(frame).not.toMatch(/blur/);
      expect(badge).toMatch(/absolute -top-3/);
      expect(badge).toContain('bg-accent-strong');
      expect(badge).toContain('text-accent-strong-foreground');
      expect(rest).toMatch(/<h3[^>]*>프로 연간<\/h3>/);
      expect(rest).toMatch(/<span class="[^"]*text-accent-strong">99,000원<\/span>/);
    });

    it(`${path}: 무료·프로 월간은 그대로 (그라데이션·그림자·보라 가격 없음), 그라데이션은 로고와 추천 카드에만`, () => {
      const markup = html(path, page);
      const pricing = /<section id="pricing".*?<\/section>/s.exec(markup)![0];
      for (const price of ['0원', '9,900원']) {
        expect(pricing).toMatch(new RegExp(`<span class="text-4xl font-semibold tracking-tight tabular-nums ">${price}</span>`));
      }
      expect((pricing.match(/bg-gradient/g) ?? []).length).toBe(1);
      const logos = [...markup.matchAll(/aria-label="HR Reward 홈"/g)].length;
      expect((markup.match(/bg-gradient/g) ?? []).length).toBe(logos + 1);
    });
  }
});
