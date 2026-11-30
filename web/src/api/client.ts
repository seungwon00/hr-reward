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

  constructor(status: number, code: string, message: string, errors: FieldError[] = []) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.errors = errors;
  }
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

function baseUrl(): string {
  const url = import.meta.env.VITE_API_BASE_URL;
  if (!url) {
    throw new Error('VITE_API_BASE_URL이 설정되지 않았습니다. web/README.md의 환경변수 항목을 참고하세요.');
  }
  return url.replace(/\/$/, '');
}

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
    return (res.status === 204 ? undefined : await res.json()) as T;
  }
  const data = (await res.json().catch(() => null)) as Partial<ErrorBody> | null;
  throw new ApiError(
    res.status,
    data?.code ?? 'UNKNOWN',
    data?.message ?? `요청을 처리하지 못했습니다. (${res.status})`,
    data?.errors ?? [],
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
