/// <reference types="node" />
import { readFileSync } from 'node:fs';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { LANDING_ART } from '@/lib/landing';
import AcademyLandingPage from '@/pages/AcademyLandingPage';
import LandingPage from '@/pages/LandingPage';
import StoreLandingPage from '@/pages/StoreLandingPage';
import { textOf } from '@/test/markup';

const auth = vi.hoisted(() => ({ isLoggedIn: vi.fn(() => false) }));
vi.mock('@/api/auth', async (original) => ({ ...(await original<typeof import('@/api/auth')>()), isLoggedIn: auth.isLoggedIn }));

afterEach(() => auth.isLoggedIn.mockReturnValue(false));

const html = (path: string, page: React.ReactElement) =>
  renderToStaticMarkup(<MemoryRouter initialEntries={[path]}>{page}</MemoryRouter>);
/** 크게 그린 "내 일터로" 버튼(/stores, text-lg)이 있는지 */
const bigWorkplaceButton = (markup: string) =>
  [...markup.matchAll(/<a\b[^>]*>/g)].some((m) => m[0].includes('href="/stores"') && m[0].includes('text-lg'));
const hrefs = (markup: string) => [...markup.matchAll(/<a[^>]*\bhref="([^"]*)"/g)].map((m) => m[1]);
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

    it(`${path}: 그림은 장식(aria-hidden, alt=""), 첫 화면 그림만 eager, 나머지는 lazy`, () => {
      const imgs = [...html(path, page).matchAll(/<img[^>]*>/g)].map((m) => m[0]);
      expect(imgs.length).toBeGreaterThan(3);
      for (const img of imgs) {
        expect(img).toContain('alt=""');
        expect(img).toContain('aria-hidden="true"');
      }
      expect(imgs.filter((img) => img.includes('loading="eager"'))).toHaveLength(1);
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

describe('랜딩 그림 파일 (public/landing)', () => {
  const read = (src: string) => readFileSync(new URL(`../../public${src}`, import.meta.url), 'utf8');

  it('목록의 그림이 모두 있고 1개 30KB 이하', () => {
    for (const art of Object.values(LANDING_ART)) {
      expect(new TextEncoder().encode(read(art.src)).length, art.src).toBeLessThanOrEqual(30 * 1024);
    }
  });

  it('외부 이미지·스크립트를 불러오지 않는다 (직접 그린 도형만)', () => {
    for (const art of Object.values(LANDING_ART)) {
      const svg = read(art.src);
      expect(svg, art.src).not.toMatch(/<image|<script|href=|url\(/);
      expect(svg, art.src).toMatch(new RegExp(`viewBox="0 0 ${art.width} ${art.height}"`));
    }
  });
});
