import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  cancelSwap, getMySwaps, getOpenSwaps, getTakePreview, openSwap, revertSwap, takeSwap,
} from '@/api/swap';
import { tokenStore } from '@/api/tokenStore';
import { stubWebStorage } from '@/test/memoryStorage';

const BASE = 'http://api.test';

let fetchMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
  stubWebStorage();
  vi.stubEnv('VITE_API_BASE_URL', BASE);
  tokenStore.clear();
  fetchMock = vi.fn((_url: string, _init: RequestInit) => Promise.resolve(new Response('{}', {
    status: 200, headers: { 'Content-Type': 'application/json' },
  })));
  vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
});

const lastCall = () => {
  const [url, init] = fetchMock.mock.calls.at(-1) as [string, RequestInit];
  return { url: url.replace(BASE, ''), method: init.method, body: init.body };
};

describe('api/swap 요청 형식', () => {
  it.each([
    ['대타 올리기', () => openSwap(1, 10), 'POST', '/api/v1/stores/1/schedules/10/swap-requests'],
    ['열린 대타 목록', () => getOpenSwaps(1), 'GET', '/api/v1/stores/1/swap-requests/open'],
    ['받기 미리보기', () => getTakePreview(1, 7), 'GET', '/api/v1/stores/1/swap-requests/7/take-preview'],
    ['받기', () => takeSwap(1, 7), 'POST', '/api/v1/stores/1/swap-requests/7/take'],
    ['취소', () => cancelSwap(1, 7), 'POST', '/api/v1/stores/1/swap-requests/7/cancel'],
    ['되돌리기', () => revertSwap(1, 7), 'POST', '/api/v1/stores/1/swap-requests/7/revert'],
    ['내 내역', () => getMySwaps(1, '2030-01-01', '2030-02-11'), 'GET',
      '/api/v1/stores/1/swap-requests/me?from=2030-01-01&to=2030-02-11'],
  ] as const)('%s', async (_name, call, method, path) => {
    await call();

    // 쓰기 요청도 본문 없이 보낸다 (서버가 요청 본문을 받지 않는다)
    expect(lastCall()).toEqual({ url: path, method, body: undefined });
  });
});
