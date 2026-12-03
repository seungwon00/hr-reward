import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DEFAULT_VIEW_SIZE, readViewSize, VIEW_SIZE_KEYS, writeViewSize } from '@/lib/viewSize';
import { stubWebStorage } from '@/test/memoryStorage';

const KEY = VIEW_SIZE_KEYS.scheduleBoard;

beforeEach(() => {
  stubWebStorage();
});

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('view size storage', () => {
  it('저장한 값이 없으면 기본값(보통)', () => {
    expect(DEFAULT_VIEW_SIZE).toBe('medium');
    expect(readViewSize(KEY)).toBe('medium');
  });

  it('저장한 크기를 읽는다', () => {
    writeViewSize(KEY, 'large');
    expect(readViewSize(KEY)).toBe('large');
  });

  it('근무표와 달력은 따로 기억한다', () => {
    writeViewSize(VIEW_SIZE_KEYS.scheduleBoard, 'small');
    writeViewSize(VIEW_SIZE_KEYS.workCalendar, 'large');
    expect(readViewSize(VIEW_SIZE_KEYS.scheduleBoard)).toBe('small');
    expect(readViewSize(VIEW_SIZE_KEYS.workCalendar)).toBe('large');
  });

  it('알 수 없는 값이면 기본값', () => {
    localStorage.setItem(KEY, 'huge');
    expect(readViewSize(KEY)).toBe('medium');
  });

  it('localStorage가 없으면 기본값으로 읽고, 저장은 조용히 넘어간다', () => {
    vi.stubGlobal('localStorage', undefined);
    expect(readViewSize(KEY)).toBe('medium');
    expect(() => writeViewSize(KEY, 'large')).not.toThrow();
  });

  it('localStorage 접근이 예외를 던져도 기본값으로 동작한다', () => {
    const blocked = () => {
      throw new DOMException('denied', 'SecurityError');
    };
    vi.stubGlobal('localStorage', { getItem: blocked, setItem: blocked, removeItem: blocked });
    expect(readViewSize(KEY)).toBe('medium');
    expect(() => writeViewSize(KEY, 'small')).not.toThrow();
  });
});
