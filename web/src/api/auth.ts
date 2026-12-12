import { ApiError, apiRequest, reissue, type TokenResponse } from '@/api/client';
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

// rememberMe: "로그인 유지". 서버로 보내지 않고 Refresh Token 저장 위치만 정한다
export async function login(request: LoginRequest, rememberMe: boolean): Promise<void> {
  const tokens = await apiRequest<TokenResponse>('/api/v1/auth/login', { method: 'POST', body: request, auth: false });
  tokenStore.save(tokens, rememberMe);
  // 이전 계정 정보를 지워 두면 헤더가 처음 그려질 때 새 계정으로 다시 불러온다
  currentUserStore.clear();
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

export function isLoggedIn(): boolean {
  return tokenStore.getRefreshToken() !== null;
}

// 서버에서 Refresh Token을 폐기한다. 서버 호출이 실패해도 이 브라우저의 토큰은 항상 지운다.
export async function logout(): Promise<void> {
  // 재발급하면 Refresh Token이 바뀌므로 요청 본문을 매번 새로 만든다 (apiRequest의 자동 재시도 대신 직접 처리)
  const request = () =>
    apiRequest<void>('/api/v1/auth/logout', {
      method: 'POST',
      body: { refreshToken: tokenStore.getRefreshToken() },
      retryOnUnauthorized: false,
    });

  try {
    if (!tokenStore.getRefreshToken()) return;
    try {
      await request();
    } catch (error) {
      if (!(error instanceof ApiError && error.status === 401)) throw error;
      await reissue();
      await request();
    }
  } catch (error) {
    console.warn('[auth] 서버 로그아웃 실패, 로컬 토큰만 삭제합니다.', error);
  } finally {
    tokenStore.clear();
    currentUserStore.clear();
  }
}
