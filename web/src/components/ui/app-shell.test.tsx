// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { tokenStore } from '@/api/tokenStore';
import { AppShell } from '@/components/ui/app-shell';
import { cleanup, render, textOf, waitFor } from '@/test/dom';

vi.mock('@/api/user', () => ({ getMe: vi.fn().mockResolvedValue({ userId: 1, name: '김사장', email: 'a@example.com', emailVerified: true }) }));

afterEach(() => {
  cleanup();
  tokenStore.clear();
});

describe('AppShell (jsdom)', () => {
  it('메뉴 → 제목 → 묶음 탭 → 본문 순서 (묶음 탭은 제목 아래, 설계 2.2)', async () => {
    await render(<AppShell title="한빛학원" nav={<span>MENU</span>} tabs={<span>TABS</span>}>BODY</AppShell>);
    const html = document.querySelector('main')!.innerHTML;
    const at = (s: string) => html.indexOf(s);
    expect(at('MENU')).toBeGreaterThanOrEqual(0);
    expect(at('MENU')).toBeLessThan(at('<h1'));
    expect(at('<h1')).toBeLessThan(at('TABS'));
    expect(at('TABS')).toBeLessThan(at('BODY'));
  });

  it('좁은 화면(sm 미만): 로고 글자·로그아웃 글자는 숨기고 아이콘만, 화면 읽기용 이름은 남긴다', async () => {
    await render(<AppShell title="x">본문</AppShell>);
    const logo = document.querySelector('header a[href="/stores"]')!;
    expect(logo.querySelector('span.sr-only')!.className).toBe('sr-only sm:not-sr-only');
    expect(logo.textContent).toBe('HR Reward');

    const logout = document.querySelector<HTMLButtonElement>('header button[aria-label="로그아웃"]')!;
    expect(logout.querySelector('span')!.className).toBe('hidden sm:inline');
    expect(logout.querySelector('svg')!.getAttribute('aria-hidden')).toBe('true');
  });

  it('사용자 메뉴 버튼의 접근 이름은 "김사장 님 메뉴" (보이는 "김사장 님"을 포함)', async () => {
    tokenStore.save('t');
    await render(<AppShell title="x">본문</AppShell>);
    const menu = await waitFor(() => document.querySelector<HTMLButtonElement>('[data-testid="user-menu"]'));
    expect(menu.getAttribute('aria-label')).toBe('김사장 님 메뉴');
    expect(menu.getAttribute('aria-label')).toContain(textOf(menu));
  });
});
