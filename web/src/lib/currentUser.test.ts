import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { Me } from '@/api/user';

const getMe = vi.fn<() => Promise<Me>>();
vi.mock('@/api/user', () => ({ getMe: () => getMe() }));

const { currentUserStore } = await import('@/lib/currentUser');

const KIM: Me = { userId: 1, name: '김사장', accountType: 'STANDARD', email: 'owner@test.com', loginId: null, emailVerified: true };
const LEE: Me = { userId: 2, name: '이매니저', accountType: 'STANDARD', email: 'manager@test.com', loginId: null, emailVerified: true };

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((r) => {
    resolve = r;
  });
  return { promise, resolve };
}

beforeEach(() => {
  currentUserStore.clear();
  getMe.mockReset();
});

afterEach(() => currentUserStore.clear());

describe('currentUserStore', () => {
  it('불러온 사용자를 저장하고 구독자에게 알린다', async () => {
    getMe.mockResolvedValue(KIM);
    const listener = vi.fn();
    const unsubscribe = currentUserStore.subscribe(listener);

    await currentUserStore.load();

    expect(currentUserStore.get()).toEqual(KIM);
    expect(listener).toHaveBeenCalledTimes(1);
    unsubscribe();
  });

  it('동시에 불러오면 요청은 한 번만 보낸다', async () => {
    getMe.mockResolvedValue(KIM);

    await Promise.all([currentUserStore.load(), currentUserStore.load()]);

    expect(getMe).toHaveBeenCalledTimes(1);
  });

  it('로그아웃(clear)하면 지운다', async () => {
    getMe.mockResolvedValue(KIM);
    await currentUserStore.load();

    currentUserStore.clear();

    expect(currentUserStore.get()).toBeNull();
  });

  it('clear 이전에 보낸 요청의 결과는 버리고, 다시 불러오면 새 계정이 들어간다', async () => {
    const slow = deferred<Me>();
    getMe.mockReturnValueOnce(slow.promise).mockResolvedValueOnce(LEE);
    const stale = currentUserStore.load();

    currentUserStore.clear(); // 이전 계정으로 불러오는 중에 다른 계정으로 로그인
    await currentUserStore.load();
    slow.resolve(KIM);
    await stale;

    expect(currentUserStore.get()).toEqual(LEE);
  });

  it('refresh는 이미 불러온 정보도 다시 받아 구독자에게 알린다 (이메일 인증 후 배너를 바로 숨김)', async () => {
    getMe.mockResolvedValueOnce({ ...KIM, emailVerified: false }).mockResolvedValueOnce(KIM);
    await currentUserStore.load();
    const listener = vi.fn();
    const unsubscribe = currentUserStore.subscribe(listener);

    const refreshing = currentUserStore.refresh();
    expect(currentUserStore.get()?.emailVerified).toBe(false); // 새 값이 올 때까지 이전 값 유지
    await refreshing;

    expect(currentUserStore.get()?.emailVerified).toBe(true);
    expect(listener).toHaveBeenCalledTimes(1);
    expect(getMe).toHaveBeenCalledTimes(2);
    unsubscribe();
  });

  it('refresh 전에 보낸 요청의 결과는 버린다', async () => {
    const slow = deferred<Me>();
    getMe.mockReturnValueOnce(slow.promise).mockResolvedValueOnce(KIM);
    const stale = currentUserStore.load();

    await currentUserStore.refresh();
    slow.resolve({ ...KIM, emailVerified: false });
    await stale;

    expect(currentUserStore.get()?.emailVerified).toBe(true);
  });

  it('실패하면 비워 두고 다음에 다시 시도할 수 있다', async () => {
    getMe.mockRejectedValueOnce(new Error('401')).mockResolvedValueOnce(KIM);

    await expect(currentUserStore.load()).rejects.toThrow('401');
    expect(currentUserStore.get()).toBeNull();
    await currentUserStore.load();

    expect(currentUserStore.get()).toEqual(KIM);
  });
});
