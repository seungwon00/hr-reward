import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { confirmPasswordReset, login, logout, requestPasswordReset } from '@/api/auth';
import { ApiError, apiRequest, parseRetryAfter, resolveBaseUrl } from '@/api/client';
import { toErrorView } from '@/api/errorMessage';
import { tokenStore } from '@/api/tokenStore';
import { currentUserStore } from '@/lib/currentUser';
import { stubWebStorage } from '@/test/memoryStorage';

const REFRESH_KEY = 'hr-reward.refreshToken';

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
});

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
    tokenStore.save({ accessToken: 'access-1', refreshToken: 'refresh-1' });
    const fetchMock = mockFetch(() => json(200, { ok: true }));

    await apiRequest('/api/v1/me');

    expect(authHeader(fetchMock.mock.calls[0][1])).toBe('Bearer access-1');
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

  it('401이면 한 번 재발급하고 새 토큰으로 재시도한다', async () => {
    tokenStore.save({ accessToken: 'expired', refreshToken: 'refresh-1' });
    const fetchMock = mockFetch((path, init) => {
      if (path === '/api/v1/auth/reissue') {
        return json(200, { accessToken: 'access-2', refreshToken: 'refresh-2', tokenType: 'Bearer', accessTokenExpiresIn: 1800 });
      }
      return authHeader(init) === 'Bearer access-2' ? json(200, { ok: true }) : unauthorized();
    });

    await expect(apiRequest('/api/v1/me')).resolves.toEqual({ ok: true });

    expect(bodyOf(callsTo(fetchMock, '/api/v1/auth/reissue')[0][1])).toEqual({ refreshToken: 'refresh-1' });
    expect(callsTo(fetchMock, '/api/v1/me')).toHaveLength(2);
    expect(tokenStore.getAccessToken()).toBe('access-2');
    expect(tokenStore.getRefreshToken()).toBe('refresh-2');
  });

  it.each([true, false])('재발급한 Refresh Token은 기존 저장소에 저장한다 (로그인 유지: %s)', async (rememberMe) => {
    tokenStore.save({ accessToken: 'expired', refreshToken: 'refresh-1' }, rememberMe);
    mockFetch((path, init) => {
      if (path === '/api/v1/auth/reissue') {
        return json(200, { accessToken: 'access-2', refreshToken: 'refresh-2', tokenType: 'Bearer', accessTokenExpiresIn: 1800 });
      }
      return authHeader(init) === 'Bearer access-2' ? json(200, {}) : unauthorized();
    });

    await apiRequest('/api/v1/me');

    const [kept, other] = rememberMe ? [localStorage, sessionStorage] : [sessionStorage, localStorage];
    expect(kept.getItem(REFRESH_KEY)).toBe('refresh-2');
    expect(other.getItem(REFRESH_KEY)).toBeNull();
  });

  it('재시도도 401이면 더 재발급하지 않고 에러를 던진다', async () => {
    tokenStore.save({ accessToken: 'expired', refreshToken: 'refresh-1' });
    const fetchMock = mockFetch((path) => path === '/api/v1/auth/reissue'
      ? json(200, { accessToken: 'access-2', refreshToken: 'refresh-2', tokenType: 'Bearer', accessTokenExpiresIn: 1800 })
      : unauthorized());

    await expect(apiRequest('/api/v1/me')).rejects.toMatchObject({ status: 401 });

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(1);
    expect(callsTo(fetchMock, '/api/v1/me')).toHaveLength(2);
  });

  it('동시에 401을 받아도 재발급은 한 번만 한다', async () => {
    tokenStore.save({ accessToken: 'expired', refreshToken: 'refresh-1' });
    const fetchMock = mockFetch((path, init) => {
      if (path === '/api/v1/auth/reissue') {
        return json(200, { accessToken: 'access-2', refreshToken: 'refresh-2', tokenType: 'Bearer', accessTokenExpiresIn: 1800 });
      }
      return authHeader(init) === 'Bearer access-2' ? json(200, {}) : unauthorized();
    });

    await Promise.all([apiRequest('/api/v1/a'), apiRequest('/api/v1/b'), apiRequest('/api/v1/c')]);

    expect(callsTo(fetchMock, '/api/v1/auth/reissue')).toHaveLength(1);
  });

  it('재발급이 실패하면 토큰을 지우고 에러를 던진다', async () => {
    tokenStore.save({ accessToken: 'expired', refreshToken: 'revoked' });
    mockFetch((path) => path === '/api/v1/auth/reissue'
      ? json(401, { code: 'A002', message: '유효하지 않은 토큰입니다.', errors: [] })
      : unauthorized());

    await expect(apiRequest('/api/v1/me')).rejects.toMatchObject({ code: 'A002' });

    expect(tokenStore.getAccessToken()).toBeNull();
    expect(tokenStore.getRefreshToken()).toBeNull();
  });

  it('auth: false 요청(로그인 실패 등)은 401이어도 재발급하지 않는다', async () => {
    tokenStore.save({ accessToken: 'access-1', refreshToken: 'refresh-1' });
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
    tokenStore.save({ accessToken: 'access-1', refreshToken: 'refresh-1' });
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
  const tokenBody = { accessToken: 'access-1', refreshToken: 'refresh-1', tokenType: 'Bearer', accessTokenExpiresIn: 1800 };

  it('로그인 유지를 체크하면 localStorage에 저장하고, rememberMe는 서버로 보내지 않는다', async () => {
    const fetchMock = mockFetch(() => json(200, tokenBody));

    await login({ email: 'user@test.com', password: 'password123!' }, true);

    expect(bodyOf(fetchMock.mock.calls[0][1])).toEqual({ email: 'user@test.com', password: 'password123!' });
    expect(localStorage.getItem(REFRESH_KEY)).toBe('refresh-1');
    expect(sessionStorage.getItem(REFRESH_KEY)).toBeNull();
  });

  it('로그인 실패가 많아 429면 Retry-After로 "N분 후 다시 시도" 문구를 만든다', async () => {
    mockFetch(() => new Response(
      JSON.stringify({ code: 'C008', message: '요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.', errors: [] }),
      { status: 429, headers: { 'Content-Type': 'application/json', 'Retry-After': '840' } },
    ));

    const error = await login({ email: 'user@test.com', password: 'wrong' }, false).catch((e: unknown) => e);

    expect(toErrorView(error).message).toBe('요청이 너무 많습니다. 14분 후 다시 시도해 주세요.');
    expect(tokenStore.getRefreshToken()).toBeNull();
  });

  it('로그인 유지를 체크하지 않으면 sessionStorage에 저장한다', async () => {
    mockFetch(() => json(200, tokenBody));

    await login({ email: 'user@test.com', password: 'password123!' }, false);

    expect(sessionStorage.getItem(REFRESH_KEY)).toBe('refresh-1');
    expect(localStorage.getItem(REFRESH_KEY)).toBeNull();
  });
});

describe('logout', () => {
  it('Access Token이 만료됐으면 재발급 후 새 Refresh Token으로 로그아웃하고 토큰을 지운다', async () => {
    tokenStore.save({ accessToken: 'expired', refreshToken: 'refresh-1' });
    const fetchMock = mockFetch((path, init) => {
      if (path === '/api/v1/auth/reissue') {
        return json(200, { accessToken: 'access-2', refreshToken: 'refresh-2', tokenType: 'Bearer', accessTokenExpiresIn: 1800 });
      }
      return authHeader(init) === 'Bearer access-2' ? json(204) : unauthorized();
    });

    await logout();

    const logoutCalls = callsTo(fetchMock, '/api/v1/auth/logout');
    expect(logoutCalls).toHaveLength(2);
    expect(bodyOf(logoutCalls[1][1])).toEqual({ refreshToken: 'refresh-2' });
    expect(tokenStore.getRefreshToken()).toBeNull();
    expect(tokenStore.getAccessToken()).toBeNull();
  });

  it('서버 호출이 실패해도 로컬 토큰은 지운다', async () => {
    tokenStore.save({ accessToken: 'access-1', refreshToken: 'refresh-1' });
    vi.spyOn(console, 'warn').mockImplementation(() => {});
    mockFetch(() => json(500, { code: 'C999', message: '서버 내부 오류가 발생했습니다.', errors: [] }));

    await logout();

    expect(tokenStore.getRefreshToken()).toBeNull();
  });
});

describe('로그인한 사용자 정보', () => {
  const me = { userId: 1, name: '김사장', email: 'owner@test.com', emailVerified: true };
  const tokenBody = { accessToken: 'access-1', refreshToken: 'refresh-1', tokenType: 'Bearer', accessTokenExpiresIn: 1800 };

  async function loadMe() {
    tokenStore.save({ accessToken: 'access-0', refreshToken: 'refresh-0' });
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
