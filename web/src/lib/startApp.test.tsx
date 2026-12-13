import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { tokenStore } from '@/api/tokenStore';
import { ServerUnavailableScreen, SERVER_UNAVAILABLE_MESSAGE } from '@/components/ui/server-unavailable';
import { startApp } from '@/lib/startApp';
import { markup, textOf } from '@/test/markup';
import { stubWebStorage } from '@/test/memoryStorage';

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
  stubWebStorage();
  vi.stubEnv('VITE_API_BASE_URL', 'http://api.test');
  tokenStore.clear();
  localStorage.setItem('hr-reward.hasSession', '1');
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

describe('startApp', () => {
  it('서버 장애면 앱 대신 안내 화면을 보여 주고, 다시 시도가 성공하면 앱을 그린다', async () => {
    const responses = [
      json(503, { code: 'C009', message: '장애', errors: [] }),
      json(200, { accessToken: 'access-1', tokenType: 'Bearer', accessTokenExpiresIn: 1800 }),
    ];
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(responses.shift()!)));
    const view = { showApp: vi.fn(), showUnavailable: vi.fn() };

    await startApp(view);

    expect(view.showApp).not.toHaveBeenCalled();
    expect(view.showUnavailable).toHaveBeenCalledTimes(1);

    const retry = view.showUnavailable.mock.calls[0][0] as () => Promise<void>;
    await retry();

    expect(view.showApp).toHaveBeenCalledTimes(1);
    expect(tokenStore.getAccessToken()).toBe('access-1');
  });

  it('401이면 로그아웃 상태로 앱을 그린다', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(json(401, { code: 'A002', message: '무효', errors: [] }))));
    const view = { showApp: vi.fn(), showUnavailable: vi.fn() };

    await startApp(view);

    expect(view.showApp).toHaveBeenCalledTimes(1);
    expect(view.showUnavailable).not.toHaveBeenCalled();
  });

  it('안내 화면에 문구와 다시 시도 버튼이 있다', () => {
    const html = markup(<ServerUnavailableScreen onRetry={() => Promise.resolve()} />);

    expect(textOf(html)).toContain(SERVER_UNAVAILABLE_MESSAGE);
    expect(textOf(html)).toContain('다시 시도');
  });
});
