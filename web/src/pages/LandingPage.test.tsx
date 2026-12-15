import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';
import LandingPage from '@/pages/LandingPage';
import { textOf } from '@/test/markup';

const landing = (path: string) =>
  textOf(renderToStaticMarkup(<MemoryRouter initialEntries={[path]}><LandingPage /></MemoryRouter>));

describe('랜딩 업종 탭', () => {
  it('기본은 알바 매장 탭: 사장님의 고민, 매장 용어', () => {
    const text = landing('/');
    expect(text).toContain('알바 매장·학원을 위한 근태·보상 관리');
    expect(text).toContain('사장님의 고민 3가지');
    expect(text).toContain('잦은 알바 이탈');
    expect(text).not.toContain('태블릿 출석 체크');
  });

  it('?for=academy면 학원 탭: 원장님의 고민, 강사 용어, 학생 기능은 "준비 중"', () => {
    const text = landing('/?for=academy');
    expect(text).toContain('원장님의 고민 3가지');
    expect(text).toContain('강사에게는');
    expect(text).toContain('강사 급여');
    expect(text).toContain('태블릿 출석 체크');
    expect(text).toContain('준비 중');
    expect(text).toContain('학생도 가입해야 하나요?');
    expect(text).not.toContain('잦은 알바 이탈');
  });

  it('학원 탭 예시 화면: 원장님 지급 쿠폰, 강사 대상 보상, 학원 시간대', () => {
    const text = landing('/?for=academy');
    expect(text).toContain('원장님 지급');
    expect(text).not.toContain('사장님');
    expect(text).toContain('수업 시간 보상');
    expect(text).toContain('커피 1잔');
    expect(text).toContain('오늘 일정 14:00–22:00');
    expect(text).toContain('12월 예상 급여');
    expect(text).not.toContain('음료 1잔 무료');
  });

  it('매장 탭 예시는 그대로: 사장님 지급, 음료 쿠폰', () => {
    const text = landing('/');
    expect(text).toContain('사장님 지급');
    expect(text).toContain('음료 1잔 무료');
    expect(text).toContain('오늘 일정 09:00–18:00');
  });

  it('요금표: 출퇴근 수정 요청·승인은 "준비 중"이 아니다 (두 탭 모두)', () => {
    for (const path of ['/', '/?for=academy']) {
      const html = renderToStaticMarkup(<MemoryRouter initialEntries={[path]}><LandingPage /></MemoryRouter>);
      const items = [...html.matchAll(/<li[^>]*>(.*?)<\/li>/gs)].map((m) => textOf(m[1]));
      const correction = items.filter((t) => t.startsWith('출퇴근 수정 요청·승인'));
      expect(correction.length).toBeGreaterThan(0);
      for (const t of correction) expect(t).not.toContain('준비 중');
    }
  });

  it('탭은 aria-selected로 현재 업종을 알린다', () => {
    const html = renderToStaticMarkup(<MemoryRouter initialEntries={['/?for=academy']}><LandingPage /></MemoryRouter>);
    expect(html).toMatch(/aria-selected="true"[^>]*data-testid="industry-tab-ACADEMY"/);
    expect(html).toMatch(/aria-selected="false"[^>]*data-testid="industry-tab-STORE"/);
  });
});
