import { login } from '@/api/auth';
import { loginPath, verifyEmailPath } from '@/lib/nextPath';

/**
 * 가입 → 인증 → 이용: 입력한 계정으로 바로 로그인해 인증 코드 입력 화면으로 보낸다 ("로그인 유지"는 끈 채로).
 * 로그인이 실패하면(요청 제한·서버 오류 등) 로그인 화면으로 보내 직접 로그인하게 한다 (signedUp 안내)
 */
export async function afterSignUpPath(email: string, password: string, next: string | null): Promise<string> {
  try {
    await login({ email, password }, false);
    return verifyEmailPath(next);
  } catch {
    return loginPath(next);
  }
}
