import { EMAIL_NOT_VERIFIED } from '@/api/errorMessage';
import { tokenStore } from '@/api/tokenStore';
import { currentUserStore } from '@/lib/currentUser';

// 백엔드 ErrorResponse와 같은 모양
export interface FieldError {
  field: string;
  reason: string;
}

interface ErrorBody {
  code: string;
  message: string;
  errors?: FieldError[];
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly errors: FieldError[];
  /** 429의 Retry-After(초). 헤더가 없거나 읽을 수 없으면 null */
  readonly retryAfterSeconds: number | null;

  constructor(status: number, code: string, message: string, errors: FieldError[] = [], retryAfterSeconds: number | null = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.errors = errors;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

// 서버는 Retry-After를 초 단위 정수로 보낸다 (GlobalExceptionHandler). 날짜 형식 등은 무시한다
export function parseRetryAfter(value: string | null): number | null {
  if (value === null || !/^\d+$/.test(value.trim())) return null;
  return Number(value.trim());
}

// Refresh Token은 본문에 없다: 서버가 HttpOnly 쿠키로 내려준다
export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  accessTokenExpiresIn: number;
}

export interface RequestOptions {
  method?: string;
  body?: unknown;
  /** false면 Authorization 헤더를 붙이지 않고 401 재발급도 하지 않는다 (로그인·회원가입 등) */
  auth?: boolean;
  /** false면 401이 와도 재발급 후 재시도하지 않는다 */
  retryOnUnauthorized?: boolean;
}

/**
 * API 기본 주소. VITE_API_BASE_URL이 있으면 그 주소를 쓴다.
 * 비어 있으면 개발 모드에서는 같은 주소(상대 경로 /api)를 써서 Vite 개발 서버 프록시가 백엔드로 넘기고,
 * 배포 빌드에서는 설정 누락이라 오류를 낸다
 */
export function resolveBaseUrl(configured: string | undefined, dev: boolean): string {
  const url = configured?.trim();
  if (url) return url.replace(/\/$/, '');
  if (dev) return '';
  throw new Error('VITE_API_BASE_URL이 설정되지 않았습니다. web/README.md의 환경변수 항목을 참고하세요.');
}

const baseUrl = () => resolveBaseUrl(import.meta.env.VITE_API_BASE_URL, import.meta.env.DEV);

// 서버가 리프레시 토큰 쿠키를 쓰는 인증 API(login·reissue·logout·logout-all)에 요구하는 CSRF 방어 헤더.
// 다른 출처의 페이지는 이 헤더를 붙이면 preflight에서 막힌다 (AuthCsrfFilter)
export const CSRF_HEADER = 'X-Requested-With';

async function send(path: string, { method = 'GET', body, auth = true }: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = { [CSRF_HEADER]: 'XMLHttpRequest' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const accessToken = tokenStore.getAccessToken();
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`;

  try {
    return await fetch(baseUrl() + path, {
      method,
      headers,
      // 리프레시 토큰 쿠키를 주고받는다. 같은 출처면 기본값과 같고, API가 다른 출처일 때도 쿠키가 실리게 한다
      credentials: 'include',
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, 'NETWORK_ERROR', '서버에 연결할 수 없습니다. 잠시 후 다시 시도해 주세요.');
  }
}

async function parse<T>(res: Response): Promise<T> {
  if (res.ok) {
    // 204나 202(빈 본문)처럼 본문이 없으면 undefined
    const text = await res.text();
    return (text === '' ? undefined : JSON.parse(text)) as T;
  }
  const data = (await res.json().catch(() => null)) as Partial<ErrorBody> | null;
  throw new ApiError(
    res.status,
    data?.code ?? 'UNKNOWN',
    data?.message ?? `요청을 처리하지 못했습니다. (${res.status})`,
    data?.errors ?? [],
    parseRetryAfter(res.headers.get('Retry-After')),
  );
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { auth = true, retryOnUnauthorized = true } = options;
  let res = await send(path, options);

  if (res.status === 401 && auth && retryOnUnauthorized && tokenStore.hasSession()) {
    await reissue();
    res = await send(path, options);
  }
  // 이메일 인증 전(403 A008)으로 거절됨: 들고 있는 토큰이 인증 전에 받은 것일 수 있다 (다른 탭에서 인증 등).
  // 재발급하면 서버가 지금의 인증 여부를 담아 주므로 한 번만 재발급하고 다시 보낸다.
  // 그래도 A008이면 정말 미인증이다: 사용자 정보를 다시 불러와 라우트 가드가 인증 화면으로 보내게 한다
  if (auth && tokenStore.hasSession() && (await isEmailNotVerified(res))) {
    await reissue();
    res = await send(path, options);
    if (await isEmailNotVerified(res)) void currentUserStore.refresh().catch(() => undefined);
  }
  return parse<T>(res);
}

// 본문은 parse가 다시 읽으므로 복사본에서 코드만 본다
async function isEmailNotVerified(res: Response): Promise<boolean> {
  if (res.status !== 403) return false;
  const data = (await res.clone().json().catch(() => null)) as Partial<ErrorBody> | null;
  return data?.code === EMAIL_NOT_VERIFIED;
}

// Refresh Token은 일회용이라 같은 쿠키로 두 번 보내면 두 번째가 실패해 로그아웃된다.
// - 한 탭 안: 동시에 여러 요청이 401을 받아도 재발급 프로미스 하나를 같이 기다린다
// - 탭 사이: 쿠키는 탭끼리 공유하므로 Web Locks로 재발급을 차례로 실행한다.
//   뒤 탭은 앞 탭이 받은 새 쿠키로 보내므로 성공한다. 지원하지 않는 환경에서는 락 없이 실행
export const REISSUE_LOCK = 'hr-reward:reissue';

let reissuing: Promise<void> | null = null;

function withReissueLock(task: () => Promise<void>): Promise<void> {
  const locks = globalThis.navigator?.locks;
  return locks ? locks.request(REISSUE_LOCK, task) : task();
}

export function reissue(): Promise<void> {
  reissuing ??= withReissueLock(async () => {
    try {
      const tokens = await apiRequest<TokenResponse>('/api/v1/auth/reissue', { method: 'POST', auth: false });
      tokenStore.save(tokens.accessToken);
    } catch (error) {
      // 토큰이 무효/만료(401)일 때만 지운다. 서버 장애(503 등)·네트워크 오류면 다음 시도를 위해 세션 표시를 남겨 둔다
      if (error instanceof ApiError && error.status === 401) tokenStore.clear();
      throw error;
    }
  }).finally(() => {
    reissuing = null;
  });
  return reissuing;
}
