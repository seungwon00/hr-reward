import type { Me } from '@/api/user';

/**
 * 이메일 인증 전 사용자를 서비스 화면(/stores 아래)에 들이지 않는 라우트 가드의 판단.
 * - wait: 사용자 정보를 불러오는 중. 아무것도 그리지 않는다
 * - verify: 인증 전. 인증 화면으로 보낸다
 * - pass: 인증됨, 또는 불러오기가 실패함(서버 오류 등). 막지 않고 각 화면의 에러 처리에 맡긴다
 */
export type EmailGate = 'wait' | 'verify' | 'pass';

export function emailGate(me: Me | null, loadFailed: boolean): EmailGate {
  if (me) return me.emailVerified ? 'pass' : 'verify';
  return loadFailed ? 'pass' : 'wait';
}
