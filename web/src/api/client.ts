import { tokenStore } from '@/api/tokenStore';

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

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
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

async function send(path: string, { method = 'GET', body, auth = true }: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const accessToken = tokenStore.getAccessToken();
  if (auth && accessToken) headers.Authorization = `Bearer ${accessToken}`;

  try {
    return await fetch(baseUrl() + path, {
      method,
      headers,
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

  if (res.status === 401 && auth && retryOnUnauthorized && tokenStore.getRefreshToken()) {
    await reissue();
    res = await send(path, options);
  }
  return parse<T>(res);
}

// 동시에 여러 요청이 401을 받아도 재발급은 한 번만 한다.
// (Refresh Token은 일회용이라 두 번 보내면 두 번째가 실패해 로그아웃된다)
let reissuing: Promise<void> | null = null;

export function reissue(): Promise<void> {
  reissuing ??= (async () => {
    try {
      const tokens = await apiRequest<TokenResponse>('/api/v1/auth/reissue', {
        method: 'POST',
        body: { refreshToken: tokenStore.getRefreshToken() },
        auth: false,
      });
      tokenStore.save(tokens);
    } catch (error) {
      // 토큰이 무효/만료일 때만 지운다. 네트워크 오류면 다음 시도를 위해 남겨 둔다
      if (error instanceof ApiError && error.status === 401) tokenStore.clear();
      throw error;
    }
  })().finally(() => {
    reissuing = null;
  });
  return reissuing;
}
