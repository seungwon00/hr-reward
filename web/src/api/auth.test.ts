import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { bootstrapSession, followAuthChangesInOtherTabs, isLoggedIn } from '@/api/auth';
import { resetAuthChannel } from '@/api/authChannel';
import { tokenStore } from '@/api/tokenStore';
import { stubWebStorage } from '@/test/memoryStorage';

const BASE = 'http://api.test';
const HINT_KEY = 'hr-reward.hasSession';
const LEGACY_KEY = 'hr-reward.refreshToken';

function json(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const error = (status: number, code: string) => json(status, { code, message: code, errors: [] });

function mockFetch(handler: () => Response | Promise<Response>) {
  const fetchMock = vi.fn((_url: string, _init: RequestInit) => handler());
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

beforeEach(() => {
  stubWebStorage();
  vi.stubEnv('VITE_API_BASE_URL', BASE);
  tokenStore.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  resetAuthChannel();
});

describe('bootstrapSession (시작 시 조용한 재발급)', () => {
  it('세션 표시가 있으면 쿠키로 재발급해 로그인 상태가 된다', async () => {
    localStorage.setItem(HINT_KEY, '1');
    const fetchMock = mockFetch(() => json(200, { accessToken: 'access-1', tokenType: 'Bearer', accessTokenExpiresIn: 1800 }));

    await expect(bootstrapSession()).resolves.toBe('authenticated');

    expect(fetchMock.mock.calls[0][0]).toBe(BASE + '/api/v1/auth/reissue');
    expect(isLoggedIn()).toBe(true);
  });

  it('세션 표시가 없으면 서버를 부르지 않고 로그아웃 상태', async () => {
    const fetchMock = mockFetch(() => json(200, {}));

    await expect(bootstrapSession()).resolves.toBe('anonymous');

    expect(fetchMock).not.toHaveBeenCalled();
    expect(isLoggedIn()).toBe(false);
  });

  it.each(['A002', 'A011'])('재발급이 401(%s)이면 세션 표시를 지우고 로그아웃 상태', async (code) => {
    localStorage.setItem(HINT_KEY, '1');
    mockFetch(() => error(401, code));

    await expect(bootstrapSession()).resolves.toBe('anonymous');

    expect(localStorage.getItem(HINT_KEY)).toBeNull();
    expect(isLoggedIn()).toBe(false);
  });

  it.each([
    ['503 C009 (Redis 장애)', () => error(503, 'C009')],
    ['500', () => error(500, 'C999')],
  ])('%s이면 세션 표시를 남기고 판단을 보류한다', async (_name, response) => {
    localStorage.setItem(HINT_KEY, '1');
    mockFetch(response);

    await expect(bootstrapSession()).resolves.toBe('unavailable');

    expect(localStorage.getItem(HINT_KEY)).toBe('1');
    expect(isLoggedIn()).toBe(false);
  });

  it('네트워크 오류면 세션 표시를 남기고 판단을 보류한다', async () => {
    localStorage.setItem(HINT_KEY, '1');
    vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('Failed to fetch'))));

    await expect(bootstrapSession()).resolves.toBe('unavailable');

    expect(localStorage.getItem(HINT_KEY)).toBe('1');
  });

  it('쿠키 전환 전에 저장한 Refresh Token을 지운다', async () => {
    localStorage.setItem(LEGACY_KEY, 'old-1');
    sessionStorage.setItem(LEGACY_KEY, 'old-2');
    mockFetch(() => json(200, {}));

    await bootstrapSession();

    expect(localStorage.getItem(LEGACY_KEY)).toBeNull();
    expect(sessionStorage.getItem(LEGACY_KEY)).toBeNull();
  });
});

describe('다른 탭의 로그인·로그아웃 따라가기', () => {
  it.each(['login', 'logout'])('다른 탭이 %s을 알리면 새로고침한다', async (message) => {
    let reloaded!: () => void;
    const reloadedPromise = new Promise<void>((resolve) => { reloaded = resolve; });
    const stop = followAuthChangesInOtherTabs(() => reloaded());
    const otherTab = new BroadcastChannel('hr-reward:auth');

    otherTab.postMessage(message);

    await expect(reloadedPromise).resolves.toBeUndefined();
    stop();
    otherTab.close();
  });
});
