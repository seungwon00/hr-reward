import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { tokenStore } from '@/api/tokenStore';
import { stubWebStorage } from '@/test/memoryStorage';

const KEY = 'hr-reward.refreshToken';
const tokens = (n: number) => ({ accessToken: `access-${n}`, refreshToken: `refresh-${n}` });

beforeEach(() => {
  stubWebStorage();
  tokenStore.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('tokenStore', () => {
  it('로그인 유지면 Refresh Token을 localStorage에 저장한다', () => {
    tokenStore.save(tokens(1), true);

    expect(localStorage.getItem(KEY)).toBe('refresh-1');
    expect(sessionStorage.getItem(KEY)).toBeNull();
    expect(tokenStore.getRefreshToken()).toBe('refresh-1');
    expect(tokenStore.getAccessToken()).toBe('access-1');
  });

  it('로그인 유지가 아니면 Refresh Token을 sessionStorage에 저장한다', () => {
    tokenStore.save(tokens(1), false);

    expect(sessionStorage.getItem(KEY)).toBe('refresh-1');
    expect(localStorage.getItem(KEY)).toBeNull();
    expect(tokenStore.getRefreshToken()).toBe('refresh-1');
  });

  it.each([true, false])('persist를 생략하면(재발급) 기존 저장소를 유지한다 (로그인 유지: %s)', (rememberMe) => {
    tokenStore.save(tokens(1), rememberMe);

    tokenStore.save(tokens(2));

    const [kept, other] = rememberMe ? [localStorage, sessionStorage] : [sessionStorage, localStorage];
    expect(kept.getItem(KEY)).toBe('refresh-2');
    expect(other.getItem(KEY)).toBeNull();
  });

  it('저장소를 바꿔 다시 로그인하면 이전 저장소의 토큰을 지운다', () => {
    tokenStore.save(tokens(1), true);

    tokenStore.save(tokens(2), false);

    expect(localStorage.getItem(KEY)).toBeNull();
    expect(sessionStorage.getItem(KEY)).toBe('refresh-2');
  });

  it('clear는 메모리와 두 저장소의 토큰을 모두 지운다', () => {
    tokenStore.save(tokens(1), true);
    sessionStorage.setItem(KEY, 'stale');

    tokenStore.clear();

    expect(tokenStore.getAccessToken()).toBeNull();
    expect(tokenStore.getRefreshToken()).toBeNull();
    expect(localStorage.getItem(KEY)).toBeNull();
    expect(sessionStorage.getItem(KEY)).toBeNull();
  });
});
