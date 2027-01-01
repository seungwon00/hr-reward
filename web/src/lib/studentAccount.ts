import type { ChildOrigin } from '@/api/studentAccount';
import type { Me } from '@/api/user';

// 학생 계정 화면 규칙 (서버 LoginId·임시 비밀번호 규칙과 같게 맞춘다)

/** 학생 계정(CHILD)인가: 학생 화면만 쓴다 */
export const isStudentAccount = (me: Pick<Me, 'accountType'> | null | undefined) => me?.accountType === 'CHILD';

/** 로그인 ID: 소문자·숫자 4~20자 (서버는 trim·소문자로 맞춘 뒤 검사한다) */
export const LOGIN_ID_RULE = '영문 소문자·숫자 4~20자';
const LOGIN_ID = /^[a-z0-9]{4,20}$/;

export const normalizeLoginId = (raw: string) => raw.trim().toLowerCase();
export const isValidLoginId = (raw: string) => LOGIN_ID.test(normalizeLoginId(raw));

export const ORIGIN_LABEL: Record<ChildOrigin, string> = {
  GUARDIAN: '보호자가 만든 계정',
  SELF: '학생이 직접 만든 계정',
};

// 원장이 발급하는 임시 비밀번호: 헷갈리는 문자(0·O·1·I·L·i·l·o)를 뺀 영문 대소문자·숫자 54종에서 12자 (서버 StudentAccountService)
const TEMPORARY_PASSWORD = /^[23456789ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz]{12}$/;

/**
 * 임시 비밀번호로 로그인했을 수 있나: 아이디(이메일이 아닌) 로그인이고 비밀번호가 임시 비밀번호 형식.
 * 직접 정한 비밀번호가 우연히 같은 형식이어도 안내만 뜬다 (강제 아님)
 */
export const mayBeTemporaryPassword = (identifier: string, password: string) =>
  !identifier.includes('@') && TEMPORARY_PASSWORD.test(password);

// 비밀번호는 어디에도 저장하지 않는다. "안내가 필요하다"는 표시만 이 탭 세션 동안 둔다
const HINT_KEY = 'hr-reward:student-temporary-password-hint';

export const temporaryPasswordHint = {
  get(): boolean {
    try {
      return sessionStorage.getItem(HINT_KEY) === '1';
    } catch {
      return false;
    }
  },
  set(on: boolean) {
    try {
      if (on) sessionStorage.setItem(HINT_KEY, '1');
      else sessionStorage.removeItem(HINT_KEY);
    } catch {
      // 저장소를 못 쓰면 안내만 빠진다
    }
  },
};
