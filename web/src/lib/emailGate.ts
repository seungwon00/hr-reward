import type { Me } from '@/api/user';
import { isStudentAccount } from '@/lib/studentAccount';

/**
 * 이메일 인증 전 사용자를 서비스 화면(/stores 아래)에 들이지 않는 라우트 가드의 판단.
 * - wait: 사용자 정보를 불러오는 중. 아무것도 그리지 않는다
 * - verify: 인증 전. 인증 화면으로 보낸다
 * - student: 학생 계정. 이메일이 없어 인증과 상관없이 학생 화면(/student)으로 보낸다 (서비스 화면은 서버도 403 A013)
 * - pass: 인증됨, 또는 불러오기가 실패함(서버 오류 등). 막지 않고 각 화면의 에러 처리에 맡긴다
 */
export type EmailGate = 'wait' | 'verify' | 'student' | 'pass';

export function emailGate(me: Me | null, loadFailed: boolean): EmailGate {
  if (me) {
    if (isStudentAccount(me)) return 'student';
    return me.emailVerified ? 'pass' : 'verify';
  }
  return loadFailed ? 'pass' : 'wait';
}

/**
 * 학생 화면(/student)에 들이는 가드의 판단. 학생 계정만 들어오고 일반 계정은 내 일터(/stores)로 보낸다.
 * 불러오기가 실패하면 막지 않는다 (학생 화면이 자기 API 에러를 보여 준다)
 */
export type StudentGate = 'wait' | 'other' | 'pass';

export function studentGate(me: Me | null, loadFailed: boolean): StudentGate {
  if (me) return isStudentAccount(me) ? 'pass' : 'other';
  return loadFailed ? 'pass' : 'wait';
}
