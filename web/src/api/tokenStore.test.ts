import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { tokenStore } from '@/api/tokenStore';
import { stubWebStorage } from '@/test/memoryStorage';

const HINT_KEY = 'hr-reward.hasSession';
const LEGACY_KEY = 'hr-reward.refreshToken';

beforeEach(() => {
  stubWebStorage();
  tokenStore.clear();
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('tokenStore', () => {
  it('Access Token은 메모리에만 두고, 저장소에는 세션 표시만 남긴다', () => {
    tokenStore.save('access-1');

    expect(tokenStore.getAccessToken()).toBe('access-1');
    expect(tokenStore.hasSession()).toBe(true);
    expect(localStorage.getItem(HINT_KEY)).toBe('1');
  });

  it('clear는 메모리 토큰과 세션 표시를 지운다', () => {
    tokenStore.save('access-1');

    tokenStore.clear();

    expect(tokenStore.getAccessToken()).toBeNull();
    expect(tokenStore.hasSession()).toBe(false);
    expect(localStorage.getItem(HINT_KEY)).toBeNull();
  });

  it('쿠키 전환 전의 Refresh Token 저장 키를 두 저장소에서 모두 지운다', () => {
    localStorage.setItem(LEGACY_KEY, 'old-1');
    sessionStorage.setItem(LEGACY_KEY, 'old-2');

    tokenStore.removeLegacyTokens();

    expect(localStorage.getItem(LEGACY_KEY)).toBeNull();
    expect(sessionStorage.getItem(LEGACY_KEY)).toBeNull();
  });
});
