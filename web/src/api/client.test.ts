import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { confirmPasswordReset, login, logout, logoutAll, requestPasswordReset } from '@/api/auth';
import { resetAuthChannel } from '@/api/authChannel';
import { ApiError, apiRequest, parseRetryAfter, REISSUE_LOCK, reissue, resolveBaseUrl } from '@/api/client';
import { toErrorView } from '@/api/errorMessage';
import { tokenStore } from '@/api/tokenStore';
import { currentUserStore } from '@/lib/currentUser';
import { stubWebStorage } from '@/test/memoryStorage';

const HINT_KEY = 'hr-reward.hasSession';

const BASE = 'http://api.test';

function json(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const unauthorized = () => json(401, { code: 'A003', message: '만료된 토큰입니다.', errors: [] });

type Handler = (path: string, init: RequestInit) => Response | Promise<Response>;

function mockFetch(handler: Handler) {
  const fetchMock = vi.fn((url: string, init: RequestInit) => handler(url.replace(BASE, ''), init));
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

const authHeader = (init: RequestInit) => (init.headers as Record<string, string>).Authorization;
const bodyOf = (init: RequestInit) => JSON.parse(init.body as string);
const headerOf = (init: RequestInit, name: string) => (init.headers as Record<string, string>)[name];
const callsTo = (fetchMock: ReturnType<typeof mockFetch>, path: string) =>
  fetchMock.mock.calls.filter(([url]) => url === BASE + path);

beforeEach(() => {
  stubWebStorage();
  vi.stubEnv('VITE_API_BASE_URL', BASE);
  tokenStore.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  vi.restoreAllMocks();
  resetAuthChannel();
});

const reissued = (n: number) => json(200, { accessToken: `access-${n}`, tokenType: 'Bearer', accessTokenExpiresIn: 1800 });

/** 저장소에 토큰 문자열이 하나도 남지 않았는지 (세션 표시 '1'만 허용) */
function expectNoTokenInStorage() {
  for (const storage of [localStorage, sessionStorage]) {
    for (const key of ['hr-reward.refreshToken', HINT_KEY]) {
      const value = storage.getItem(key);
      expect(value === null || value === '1').toBe(true);
    }
  }
}

describe('API 기본 주소', () => {
  it('값이 있으면 그 주소를 쓰고 끝의 / 는 뗀다', () => {
    expect(resolveBaseUrl('http://localhost:8080/', true)).toBe('http://localhost:8080');
    expect(resolveBaseUrl('https://api.example.com', false)).toBe('https://api.example.com');
  });

  it('비어 있으면 개발 모드에서는 같은 주소(상대 경로)를 쓴다', () => {
    expect(resolveBaseUrl(undefined, true)).toBe('');
    expect(resolveBaseUrl('', true)).toBe('');
    expect(resolveBaseUrl('  ', true)).toBe('');
  });

  it('배포 빌드에서 비어 있으면 설정 누락으로 오류', () => {
    expect(() => resolveBaseUrl(undefined, false)).toThrow('VITE_API_BASE_URL');
    expect(() => resolveBaseUrl('', false)).toThrow('VITE_API_BASE_URL');
  });

  it('개발 모드에서 값을 비우면 /api 상대 경로로 요청한다 (Vite 프록시가 백엔드로 넘김)', async () => {
    vi.stubEnv('VITE_API_BASE_URL', '');
    vi.stubEnv('DEV', true);
    const fetchMock = vi.fn((_url: string, _init: RequestInit) => json(200, { ok: true }));
    vi.stubGlobal('fetch', fetchMock);

    await apiRequest('/api/v1/me');

    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/me');
  });
});

describe('apiRequest', () => {
  it('Access Token이 있으면 Authorization 헤더를 붙인다', async () => {
    tokenStore.save('access-1');
    const fetchMock = mockFetch(() => json(200, { ok: true }));

    await apiRequest('/api/v1/me');

    expect(authHeader(fetchMock.mock.calls[0][1])).toBe('Bearer access-1');
  });

  it('쿠키를 주고받도록 credentials: include와 CSRF 헤더를 붙인다', async () => {
    const fetchMock = mockFetch(() => json(200, {}));

    await apiRequest('/api/v1/auth/login', { method: 'POST', body: {}, auth: false });

    const init = fetchMock.mock.calls[0][1];
    expect(init.credentials).toBe('include');
    expect(headerOf(init, 'X-Requested-With')).toBe('XMLHttpRequest');
  });

  it('에러 응답의 code, message, errors를 ApiError로 전달한다', async () => {
    mockFetch(() => json(400, {
      code: 'C001',
      message: '입력값이 올바르지 않습니다.',
      errors: [{ field: 'email', reason: '이메일 형식이 아닙니다.' }],
    }));

    const error = await apiRequest('/api/v1/auth/signup', { method: 'POST', body: {}, auth: false })
      .catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({
      status: 400,
      code: 'C001',
      message: '입력값이 올바르지 않습니다.',
      errors: [{ field: 'email', reason: '이메일 형식이 아닙니다.' }],
    });
  });

  it('401이면 쿠키로 한 번 재발급하고 새 토큰으로 재시도한다', async () => {
    tokenStore.save('expired');
    const fetchMock = mockFetch((path, init) => {
      if (path === '/api/v1/auth/reissue') return reissued(2);
      return authHeader(init) === 'Bearer access-2' ? json(200, { ok: true }) : unauthorized();
    });

    await expect(apiRequest('/api/v1/me')).resolves.toEqual({ ok: true });

    const [, reissueInit] = callsTo(fetchMock, '/api/v1/auth/reissue')[0];
    expect(reissueInit.body).toBeUndefined();
    expect(reissueInit.credentials).toBe('include');
    expect(callsTo(fetchMock, '/api/v1/me')).toHaveLength(2);
    expect(tokenStore.getAccessToken()).toBe('access-2');
    expectNoTokenInStorage();
  });

  it('세션 표시가 없으면 401이어도 재발급하지 않는다', async () => {
    const fetchMock = mockFetch(() => unauthorized());

    await expect(apiRequest('/api/v1/me')).rejects.toMatchObject({ status: 401 });

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(0);
  });

  it('재시도도 401이면 더 재발급하지 않고 에러를 던진다', async () => {
    tokenStore.save('expired');
    const fetchMock = mockFetch((path) => path === '/api/v1/auth/reissue' ? reissued(2) : unauthorized());

    await expect(apiRequest('/api/v1/me')).rejects.toMatchObject({ status: 401 });

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(1);
    expect(callsTo(fetchMock, '/api/v1/me')).toHaveLength(2);
  });

  it('동시에 401을 받아도 재발급은 한 번만 한다', async () => {
    tokenStore.save('expired');
    const fetchMock = mockFetch((path, init) => {
      if (path === '/api/v1/auth/reissue') return reissued(2);
      return authHeader(init) === 'Bearer access-2' ? json(200, {}) : unauthorized();
    });

    await Promise.all([apiRequest('/api/v1/a'), apiRequest('/api/v1/b'), apiRequest('/api/v1/c')]);

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(1);
  });

  it('재발급이 401이면 토큰과 세션 표시를 지우고 에러를 던진다', async () => {
    tokenStore.save('expired');
    mockFetch((path) => path === '/api/v1/auth/reissue'
      ? json(401, { code: 'A002', message: '유효하지 않은 토큰입니다.', errors: [] })
      : unauthorized());

    await expect(apiRequest('/api/v1/me')).rejects.toMatchObject({ code: 'A002' });

    expect(tokenStore.getAccessToken()).toBeNull();
    expect(tokenStore.hasSession()).toBe(false);
  });

  it('재발급이 503(서버 장애)이면 세션 표시를 남긴다', async () => {
    tokenStore.save('expired');
    mockFetch((path) => path === '/api/v1/auth/reissue'
      ? json(503, { code: 'C009', message: '일시적으로 로그인 상태를 확인할 수 없습니다.', errors: [] })
      : unauthorized());

    await expect(apiRequest('/api/v1/me')).rejects.toMatchObject({ code: 'C009' });

    expect(tokenStore.hasSession()).toBe(true);
  });

  it('auth: false 요청(로그인 실패 등)은 401이어도 재발급하지 않는다', async () => {
    tokenStore.save('access-1');
    const fetchMock = mockFetch(() => json(401, { code: 'A001', message: '이메일 또는 비밀번호가 올바르지 않습니다.', errors: [] }));

    await expect(apiRequest('/api/v1/auth/login', { method: 'POST', body: {}, auth: false }))
      .rejects.toMatchObject({ code: 'A001' });

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(authHeader(fetchMock.mock.calls[0][1])).toBeUndefined();
  });

  it('202처럼 본문이 비어 있는 성공 응답은 undefined를 반환한다', async () => {
    mockFetch(() => new Response(null, { status: 202 }));

    await expect(apiRequest('/api/v1/auth/password-reset/request', { method: 'POST', body: {}, auth: false }))
      .resolves.toBeUndefined();
  });

  it('429면 Retry-After(초)를 ApiError에 담는다', async () => {
    mockFetch(() => new Response(
      JSON.stringify({ code: 'C008', message: '요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.', errors: [] }),
      { status: 429, headers: { 'Content-Type': 'application/json', 'Retry-After': '120' } },
    ));

    await expect(apiRequest('/api/v1/auth/password-reset/request', { method: 'POST', body: {}, auth: false }))
      .rejects.toMatchObject({ status: 429, code: 'C008', retryAfterSeconds: 120 });
  });

  it('서버에 연결할 수 없으면 NETWORK_ERROR를 던진다', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('Failed to fetch'))));

    await expect(apiRequest('/api/v1/me')).rejects.toMatchObject({ status: 0, code: 'NETWORK_ERROR' });
  });
});

describe('여러 탭 동시 재발급 (Web Locks)', () => {
  // 브라우저처럼 같은 이름의 락을 차례로 실행하는 가짜 navigator.locks
  function fakeLocks() {
    let tail: Promise<unknown> = Promise.resolve();
    const names: string[] = [];
    const request = vi.fn((name: string, task: () => Promise<unknown>) => {
      names.push(name);
      const run = tail.then(task);
      tail = run.catch(() => undefined);
      return run;
    });
    vi.stubGlobal('navigator', { locks: { request } });
    return { request, names };
  }

  it('재발급은 탭 공용 락 안에서 실행한다', async () => {
    const { names } = fakeLocks();
    tokenStore.save('expired');
    mockFetch(() => reissued(2));

    await reissue();

    expect(names).toEqual([REISSUE_LOCK]);
    expect(tokenStore.getAccessToken()).toBe('access-2');
  });

  it('두 탭이 동시에 재발급해도 차례로 실행되어 뒤 탭은 앞 탭이 받은 새 쿠키로 보낸다', async () => {
    fakeLocks();
    tokenStore.save('expired');
    // 쿠키 저장소 흉내: 재발급 응답마다 쿠키가 바뀌고, 이미 쓴 쿠키로 오면 401
    let cookie = 'rt-1';
    const used = new Set<string>();
    let inFlight = 0;
    let maxInFlight = 0;
    mockFetch(async () => {
      inFlight += 1;
      maxInFlight = Math.max(maxInFlight, inFlight);
      const sent = cookie;
      await new Promise((resolve) => setTimeout(resolve, 5));
      inFlight -= 1;
      if (used.has(sent)) return json(401, { code: 'A002', message: '유효하지 않은 토큰입니다.', errors: [] });
      used.add(sent);
      cookie = `rt-${used.size + 1}`;
      return reissued(used.size + 1);
    });

    // 다른 탭은 별도 모듈 인스턴스라 탭 안 중복 제거(reissuing)가 공유되지 않는다 → 락만으로 막히는지 본다
    const otherTab = withReissueOfAnotherTab();
    await Promise.all([reissue(), otherTab()]);

    expect(maxInFlight).toBe(1);
    expect(tokenStore.hasSession()).toBe(true);
  });

  it('Web Locks를 지원하지 않으면 락 없이 재발급한다', async () => {
    vi.stubGlobal('navigator', {});
    tokenStore.save('expired');
    mockFetch(() => reissued(2));

    await reissue();

    expect(tokenStore.getAccessToken()).toBe('access-2');
  });

  // 같은 락 구현을 쓰지만 탭 안 프로미스 공유가 없는 "다른 탭"의 재발급
  function withReissueOfAnotherTab() {
    return async () => {
      vi.resetModules();
      const other = await import('@/api/client');
      await other.reissue();
    };
  }
});

describe('parseRetryAfter', () => {
  it('초 단위 정수만 읽는다', () => {
    expect(parseRetryAfter('120')).toBe(120);
    expect(parseRetryAfter(' 5 ')).toBe(5);
  });

  it('없거나 날짜 형식 등은 null', () => {
    expect(parseRetryAfter(null)).toBeNull();
    expect(parseRetryAfter('')).toBeNull();
    expect(parseRetryAfter('Wed, 21 Oct 2026 07:28:00 GMT')).toBeNull();
    expect(parseRetryAfter('-1')).toBeNull();
  });
});

describe('비밀번호 재설정 API', () => {
  it('재설정 요청은 이메일을 본문으로 보내고 인증 헤더를 붙이지 않는다', async () => {
    tokenStore.save('access-1');
    const fetchMock = mockFetch(() => new Response(null, { status: 202 }));

    await requestPasswordReset('user@test.com');

    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(BASE + '/api/v1/auth/password-reset/request');
    expect(bodyOf(init)).toEqual({ email: 'user@test.com' });
    expect(authHeader(init)).toBeUndefined();
  });

  it('재설정 확인은 토큰을 쿼리스트링이 아닌 본문으로 보낸다', async () => {
    const fetchMock = mockFetch(() => json(204));

    await confirmPasswordReset('reset-token', 'newPassword1!');

    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(BASE + '/api/v1/auth/password-reset/confirm');
    expect(bodyOf(init)).toEqual({ token: 'reset-token', newPassword: 'newPassword1!' });
  });
});

describe('login', () => {
  const tokenBody = { accessToken: 'access-1', tokenType: 'Bearer', accessTokenExpiresIn: 1800 };

  it.each([true, false])('로그인 유지(%s)를 서버로 보내고, 저장소에는 토큰을 남기지 않는다', async (rememberMe) => {
    const fetchMock = mockFetch(() => json(200, tokenBody));

    await login({ email: 'user@test.com', password: 'password123!' }, rememberMe);

    expect(bodyOf(fetchMock.mock.calls[0][1])).toEqual({ email: 'user@test.com', password: 'password123!', rememberMe });
    expect(tokenStore.getAccessToken()).toBe('access-1');
    expect(tokenStore.hasSession()).toBe(true);
    expectNoTokenInStorage();
  });

  it('로그인 실패가 많아 429면 Retry-After로 "N분 후 다시 시도" 문구를 만든다', async () => {
    mockFetch(() => new Response(
      JSON.stringify({ code: 'C008', message: '요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.', errors: [] }),
      { status: 429, headers: { 'Content-Type': 'application/json', 'Retry-After': '840' } },
    ));

    const error = await login({ email: 'user@test.com', password: 'wrong' }, false).catch((e: unknown) => e);

    expect(toErrorView(error).message).toBe('요청이 너무 많습니다. 14분 후 다시 시도해 주세요.');
    expect(tokenStore.hasSession()).toBe(false);
  });
});

describe('logout', () => {
  it('Access Token 없이 쿠키만으로 로그아웃하고 로그인 상태를 지운다', async () => {
    tokenStore.save('expired');
    const fetchMock = mockFetch(() => json(204));

    await logout();

    const [[, init]] = callsTo(fetchMock, '/api/v1/auth/logout');
    expect(authHeader(init)).toBeUndefined();
    expect(init.body).toBeUndefined();
    expect(tokenStore.getAccessToken()).toBeNull();
    expect(tokenStore.hasSession()).toBe(false);
  });

  it('서버 호출이 실패해도 로그인 상태는 지운다', async () => {
    tokenStore.save('access-1');
    vi.spyOn(console, 'warn').mockImplementation(() => {});
    mockFetch(() => json(500, { code: 'C999', message: '서버 내부 오류가 발생했습니다.', errors: [] }));

    await logout();

    expect(tokenStore.hasSession()).toBe(false);
  });

  it('다른 탭에 로그아웃을 알린다', async () => {
    tokenStore.save('access-1');
    mockFetch(() => json(204));
    const otherTab = new BroadcastChannel('hr-reward:auth');
    const received = new Promise((resolve) => otherTab.addEventListener('message', (e) => resolve(e.data), { once: true }));

    await logout();

    await expect(received).resolves.toBe('logout');
    otherTab.close();
  });
});

describe('logoutAll', () => {
  it('모든 기기에서 로그아웃하고 이 브라우저의 로그인 상태를 지운다', async () => {
    tokenStore.save('access-1');
    const fetchMock = mockFetch(() => json(204));

    await logoutAll();

    const [[, init]] = callsTo(fetchMock, '/api/v1/auth/logout-all');
    expect(authHeader(init)).toBe('Bearer access-1');
    expect(tokenStore.hasSession()).toBe(false);
  });

  it('서버가 실패하면 에러를 던지고 로그인 상태를 유지한다', async () => {
    tokenStore.save('access-1');
    mockFetch(() => json(503, { code: 'C009', message: '일시적으로 로그인 상태를 확인할 수 없습니다.', errors: [] }));

    await expect(logoutAll()).rejects.toMatchObject({ code: 'C009' });

    expect(tokenStore.hasSession()).toBe(true);
  });
});

describe('로그인한 사용자 정보', () => {
  const me = { userId: 1, name: '김사장', email: 'owner@test.com', emailVerified: true };
  const tokenBody = { accessToken: 'access-1', tokenType: 'Bearer', accessTokenExpiresIn: 1800 };

  async function loadMe() {
    tokenStore.save('access-0');
    mockFetch((path) => (path === '/api/v1/users/me' ? json(200, me) : json(204)));
    await currentUserStore.load();
    expect(currentUserStore.get()).toEqual(me);
  }

  it('로그아웃하면 지운다', async () => {
    await loadMe();

    await logout();

    expect(currentUserStore.get()).toBeNull();
  });

  it('다른 계정으로 로그인하면 이전 정보를 지운다', async () => {
    await loadMe();
    mockFetch(() => json(200, tokenBody));

    await login({ email: 'manager@test.com', password: 'password123!' }, false);

    expect(currentUserStore.get()).toBeNull();
  });
});

describe('이메일 인증 전(403 A008) 재시도', () => {
  const notVerified = () => json(403, { code: 'A008', message: '이메일 인증 후 이용할 수 있습니다.', errors: [] });
  const me = { userId: 1, name: '김사장', email: 'owner@test.com', emailVerified: false };

  it('재발급하고 원래 요청을 한 번 다시 보내 성공한다 (인증 전에 받은 토큰)', async () => {
    tokenStore.save('access-0');
    let n = 0;
    const fetchMock = mockFetch((path, init) => {
      if (path === '/api/v1/auth/reissue') return reissued(++n);
      if (path === '/api/v1/me/stores') return authHeader(init) === 'Bearer access-1' ? json(200, []) : notVerified();
      return json(204);
    });
    const refresh = vi.spyOn(currentUserStore, 'refresh');

    await expect(apiRequest('/api/v1/me/stores')).resolves.toEqual([]);

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(1);
    expect(callsTo(fetchMock, '/api/v1/me/stores')).toHaveLength(2);
    expect(refresh).not.toHaveBeenCalled();
  });

  it('재발급 후에도 A008이면 한 번만 다시 보내고 에러를 던지며, 사용자 정보를 다시 불러온다', async () => {
    tokenStore.save('access-0');
    let n = 0;
    const fetchMock = mockFetch((path) => {
      if (path === '/api/v1/auth/reissue') return reissued(++n);
      if (path === '/api/v1/users/me') return json(200, me);
      return notVerified();
    });
    const refresh = vi.spyOn(currentUserStore, 'refresh');

    await expect(apiRequest('/api/v1/me/stores')).rejects.toMatchObject({ status: 403, code: 'A008' });

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(1);
    expect(callsTo(fetchMock, '/api/v1/me/stores')).toHaveLength(2);
    expect(refresh).toHaveBeenCalledTimes(1);
    await vi.waitFor(() => expect(currentUserStore.get()).toEqual(me));
    currentUserStore.clear();
  });

  it('다른 403은 재발급하지 않는다', async () => {
    tokenStore.save('access-0');
    const fetchMock = mockFetch(() => json(403, { code: 'C005', message: '접근 권한이 없습니다.', errors: [] }));

    await expect(apiRequest('/api/v1/stores/1/members')).rejects.toMatchObject({ status: 403, code: 'C005' });

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(0);
    expect(callsTo(fetchMock, '/api/v1/stores/1/members')).toHaveLength(1);
  });

  it('인증 헤더를 붙이지 않는 요청(auth: false)은 재발급하지 않는다', async () => {
    tokenStore.save('access-0');
    const fetchMock = mockFetch(() => notVerified());

    await expect(apiRequest('/api/v1/auth/login', { method: 'POST', auth: false })).rejects.toMatchObject({ code: 'A008' });

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(0);
  });
});
