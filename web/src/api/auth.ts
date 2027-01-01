import { ApiError, apiRequest, reissue, type TokenResponse } from '@/api/client';
import { broadcastAuth, onAuthMessage } from '@/api/authChannel';
import { tokenStore } from '@/api/tokenStore';
import type { AgreedTerms } from '@/api/terms';
import { currentUserStore } from '@/lib/currentUser';

export interface LoginRequest {
  email: string;
  password: string;
}

export interface SignUpRequest {
  name: string;
  email: string;
  phone: string;
  password: string;
  /** GET /terms로 받은 약관 중 동의한 것 (type·version 그대로) */
  agreedTerms: AgreedTerms[];
}

export interface SignUpResponse {
  userId: number;
}

export function signUp(request: SignUpRequest): Promise<SignUpResponse> {
  return apiRequest<SignUpResponse>('/api/v1/auth/signup', { method: 'POST', body: request, auth: false });
}

// rememberMe: "로그인 유지". 서버가 Refresh Token 쿠키를 만료가 있는 쿠키(true)·세션 쿠키(false)로 내려준다
export async function login(request: LoginRequest, rememberMe: boolean): Promise<void> {
  const tokens = await apiRequest<TokenResponse>('/api/v1/auth/login', {
    method: 'POST',
    body: { ...request, rememberMe },
    auth: false,
  });
  tokenStore.save(tokens.accessToken);
  // 이전 계정 정보를 지워 두면 헤더가 처음 그려질 때 새 계정으로 다시 불러온다
  currentUserStore.clear();
  broadcastAuth('login');
}

// 계정 유무와 관계없이 항상 202. 429(요청 횟수 초과)만 에러
export function requestPasswordReset(email: string): Promise<void> {
  return apiRequest<void>('/api/v1/auth/password-reset/request', { method: 'POST', body: { email }, auth: false });
}

// 토큰은 항상 POST 본문으로 보낸다 (쿼리스트링이면 서버 접근 로그에 남는다)
export function confirmPasswordReset(token: string, newPassword: string): Promise<void> {
  return apiRequest<void>('/api/v1/auth/password-reset/confirm', {
    method: 'POST',
    body: { token, newPassword },
    auth: false,
  });
}

// 인증 코드 재발송. 60초 안이면 429 (Retry-After)
export function sendVerificationCode(): Promise<void> {
  return apiRequest<void>('/api/v1/auth/email-verification/send', { method: 'POST' });
}

export function verifyEmail(code: string): Promise<void> {
  return apiRequest<void>('/api/v1/auth/email-verification/verify', { method: 'POST', body: { code } });
}

// 시작할 때 bootstrapSession이 메모리에 Access Token을 채운 뒤에만 true. 재발급이 401로 끝나면 false가 된다
export function isLoggedIn(): boolean {
  return tokenStore.getAccessToken() !== null;
}

/**
 * - authenticated: 쿠키로 재발급 성공
 * - anonymous: 세션 표시가 없거나 재발급이 401(A002 무효·A011 세션 종료) → 로그아웃 상태
 * - unavailable: 서버 장애(503 C009 등)·네트워크 오류. 세션 표시를 지우지 않고 로그인 판단을 보류한다
 */
export type BootstrapResult = 'authenticated' | 'anonymous' | 'unavailable';

/**
 * 앱 시작(새로고침) 때 한 번: 메모리의 Access Token은 사라졌으므로 HttpOnly 쿠키로 조용히 재발급한다.
 * 장애 때 로그아웃시키지 않는 것은 서버의 "확인할 수 없으면 503" 원칙(PR #45)과 같다
 */
export async function bootstrapSession(): Promise<BootstrapResult> {
  tokenStore.removeLegacyTokens();
  if (!tokenStore.hasSession()) return 'anonymous';
  try {
    await reissue();
    return 'authenticated';
  } catch (error) {
    // 401이면 reissue가 이미 세션 표시를 지웠다
    if (error instanceof ApiError && error.status === 401) return 'anonymous';
    return 'unavailable';
  }
}

/** 이 브라우저의 로그인 상태를 지운다 (서버 세션이 이미 끝났을 때: 로그아웃·학생 본인 비밀번호 변경·계정 삭제) */
export function endLocalSession() {
  tokenStore.clear();
  currentUserStore.clear();
  broadcastAuth('logout');
}

// 서버에서 이 브라우저의 Refresh Token을 폐기하고 쿠키를 지운다. 쿠키만으로 동작해 Access Token이 만료돼도 된다.
// 서버 호출이 실패해도 이 브라우저의 로그인 상태는 항상 지운다
export async function logout(): Promise<void> {
  try {
    await apiRequest<void>('/api/v1/auth/logout', { method: 'POST', auth: false });
  } catch (error) {
    console.warn('[auth] 서버 로그아웃 실패, 이 브라우저의 로그인 상태만 지웁니다.', error);
  } finally {
    endLocalSession();
  }
}

// 모든 기기에서 로그아웃: 이 계정의 모든 세션을 서버에서 끝낸다. 실패하면 에러를 던진다 (끝났는지 알 수 없으므로)
export async function logoutAll(): Promise<void> {
  await apiRequest<void>('/api/v1/auth/logout-all', { method: 'POST' });
  endLocalSession();
}

/**
 * 다른 탭의 로그인·로그아웃을 따라간다. 새로고침해서 시작 절차(bootstrapSession)를 다시 밟는다:
 * 로그아웃이면 세션 표시가 없어 로그아웃 상태로, 로그인이면 새 쿠키로 재발급해 같은 계정으로
 */
export function followAuthChangesInOtherTabs(reload: () => void = () => window.location.reload()): () => void {
  return onAuthMessage(() => reload());
}
