import { useState } from 'react';

// 근무표·달력의 보기 크기. 화면마다 따로 localStorage에 기억한다

export type ViewSize = 'small' | 'medium' | 'large';

export const VIEW_SIZES: { key: ViewSize; label: string }[] = [
  { key: 'small', label: '작게' },
  { key: 'medium', label: '보통' },
  { key: 'large', label: '크게' },
];

export const DEFAULT_VIEW_SIZE: ViewSize = 'medium';

export const VIEW_SIZE_KEYS = {
  scheduleBoard: 'hr-reward.viewSize.scheduleBoard',
  workCalendar: 'hr-reward.viewSize.workCalendar',
} as const;

const isViewSize = (value: unknown): value is ViewSize => VIEW_SIZES.some((s) => s.key === value);

/** 저장된 크기. 저장소를 못 쓰거나(사생활 보호 모드, 차단) 값이 이상하면 기본값 */
export function readViewSize(key: string): ViewSize {
  try {
    const saved = globalThis.localStorage?.getItem(key);
    return isViewSize(saved) ? saved : DEFAULT_VIEW_SIZE;
  } catch {
    return DEFAULT_VIEW_SIZE;
  }
}

/** 저장 실패(용량 초과, 차단)는 무시한다. 화면 크기는 이번 방문 동안만 유지된다 */
export function writeViewSize(key: string, size: ViewSize): void {
  try {
    globalThis.localStorage?.setItem(key, size);
  } catch {
    // 기억하지 못해도 동작에는 문제없다
  }
}

export function useViewSize(key: string): [ViewSize, (size: ViewSize) => void] {
  const [size, setSize] = useState(() => readViewSize(key));
  const change = (next: ViewSize) => {
    setSize(next);
    writeViewSize(key, next);
  };
  return [size, change];
}
