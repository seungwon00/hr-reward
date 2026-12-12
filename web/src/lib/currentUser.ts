import { useEffect, useSyncExternalStore } from 'react';
import { tokenStore } from '@/api/tokenStore';
import { getMe, type Me } from '@/api/user';

/**
 * 로그인한 사용자(헤더의 "이름 님"). 화면 사이에 공유하려고 모듈 수준에 둔다.
 * - 로그인 직후·새로고침: 헤더가 처음 그려질 때 비어 있으면 불러온다
 * - 로그인·로그아웃: clear()로 지운다 (다른 계정으로 다시 로그인해도 이전 이름이 남지 않게)
 */
let user: Me | null = null;
let pending: Promise<void> | null = null;
// clear() 이후에 끝난 이전 요청의 결과는 버린다
let generation = 0;
const listeners = new Set<() => void>();

const emit = () => listeners.forEach((listener) => listener());

export const currentUserStore = {
  get: () => user,

  subscribe(listener: () => void) {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },

  /** 진행 중인 요청이 있으면 그 요청을 같이 기다린다 */
  load(): Promise<void> {
    if (pending) return pending;
    const requested = generation;
    const request = getMe()
      .then((me) => {
        if (requested !== generation) return;
        user = me;
        emit();
      })
      .finally(() => {
        if (pending === request) pending = null;
      });
    pending = request;
    return request;
  },

  clear() {
    generation += 1;
    pending = null;
    if (user !== null) {
      user = null;
      emit();
    }
  },

  /**
   * 서버에서 바뀐 정보(이메일 인증 등)를 반영한다. 진행 중인 이전 요청 결과는 버리고 새로 불러오며,
   * 새 값이 올 때까지 이전 값을 유지해 헤더의 이름이 깜빡이지 않는다
   */
  refresh(): Promise<void> {
    generation += 1;
    pending = null;
    return currentUserStore.load();
  },
};

export function useCurrentUser(): Me | null {
  const me = useSyncExternalStore(currentUserStore.subscribe, currentUserStore.get);
  useEffect(() => {
    // 실패(401 등)는 각 화면의 API 에러 처리에 맡기고 여기서는 비워 둔다
    if (me === null && tokenStore.getRefreshToken() !== null) currentUserStore.load().catch(() => undefined);
  }, [me]);
  return me;
}
