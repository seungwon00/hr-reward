import { describe, expect, it, vi } from 'vitest';
import { clearResetToken, extractResetToken, takeResetToken } from '@/lib/resetToken';

function memoryStorage() {
  const store = new Map<string, string>();
  return {
    getItem: (key: string) => store.get(key) ?? null,
    setItem: (key: string, value: string) => void store.set(key, value),
    removeItem: (key: string) => void store.delete(key),
  };
}

function fakeHistory(state: unknown = { idx: 3 }) {
  return { state, replaceState: vi.fn() };
}

const at = (hash: string, search = '') => ({ pathname: '/reset-password', search, hash });

describe('extractResetToken', () => {
  it('#token= 프래그먼트에서 토큰을 꺼낸다', () => {
    expect(extractResetToken('#token=abc-DEF_123')).toBe('abc-DEF_123');
    expect(extractResetToken('token=abc')).toBe('abc');
  });

  it('다른 값이 함께 있어도 token만 꺼낸다', () => {
    expect(extractResetToken('#foo=1&token=abc')).toBe('abc');
  });

  it('토큰이 없거나 비어 있으면 null', () => {
    expect(extractResetToken('')).toBeNull();
    expect(extractResetToken('#')).toBeNull();
    expect(extractResetToken('#token=')).toBeNull();
    expect(extractResetToken('#token=%20')).toBeNull();
    expect(extractResetToken('#other=abc')).toBeNull();
  });
});

describe('takeResetToken', () => {
  it('주소의 토큰을 저장소로 옮기고 주소창에서 프래그먼트를 지운다', () => {
    const storage = memoryStorage();
    const history = fakeHistory();

    expect(takeResetToken(at('#token=abc'), history, storage)).toBe('abc');

    expect(storage.getItem('hr-reward.passwordResetToken')).toBe('abc');
    // 라우터가 둔 history.state는 유지하고 주소만 바꾼다
    expect(history.replaceState).toHaveBeenCalledWith({ idx: 3 }, '', '/reset-password');
  });

  it('쿼리스트링은 남기고 프래그먼트만 지운다', () => {
    const history = fakeHistory();

    takeResetToken(at('#token=abc', '?from=mail'), history, memoryStorage());

    expect(history.replaceState).toHaveBeenCalledWith({ idx: 3 }, '', '/reset-password?from=mail');
  });

  it('주소에 토큰이 없으면(새로고침) 저장소의 토큰을 쓰고 주소는 건드리지 않는다', () => {
    const storage = memoryStorage();
    takeResetToken(at('#token=abc'), fakeHistory(), storage);
    const history = fakeHistory();

    expect(takeResetToken(at(''), history, storage)).toBe('abc');
    expect(history.replaceState).not.toHaveBeenCalled();
  });

  it('새 링크로 들어오면 저장된 이전 토큰을 덮어쓴다', () => {
    const storage = memoryStorage();
    takeResetToken(at('#token=old'), fakeHistory(), storage);

    expect(takeResetToken(at('#token=new'), fakeHistory(), storage)).toBe('new');
    expect(storage.getItem('hr-reward.passwordResetToken')).toBe('new');
  });

  it('주소에도 저장소에도 없으면 null', () => {
    expect(takeResetToken(at(''), fakeHistory(), memoryStorage())).toBeNull();
  });

  it('clearResetToken 후에는 토큰이 없다', () => {
    const storage = memoryStorage();
    takeResetToken(at('#token=abc'), fakeHistory(), storage);

    clearResetToken(storage);

    expect(takeResetToken(at(''), fakeHistory(), storage)).toBeNull();
  });
});
